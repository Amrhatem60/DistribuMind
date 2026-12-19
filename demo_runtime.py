import argparse
import json
import os
import secrets
import socket
import subprocess
import sys
import time
from pathlib import Path
from urllib.request import urlopen


ROOT = Path(__file__).resolve().parent
DEMO_ROOT = ROOT / "artifacts" / "academic-demo"
RUNTIME = DEMO_ROOT / "runtime"
PGDATA = DEMO_ROOT / "postgresql"
LOGS = DEMO_ROOT / "logs"
PG_BIN = ROOT / "artifacts" / "academic-priority" / "dependencies" / "pg16" / "pgsql" / "bin"
JAR = ROOT / "Backend" / "target" / "distribumind-backend-0.1.0.jar"
FRONTEND_DIST = DEMO_ROOT / "frontend-dist"
CONFIG = RUNTIME / "config.json"
RELEASE_POINTER = RUNTIME / "release-build.txt"

HOST = "127.0.0.1"
DB_NAME = "academic_demo"
DB_USER = "academic_demo"
DB_PORT = 55492
API_PORT = 18892
UI_PORT = 15892
AI_PORT = 18092


def ensure_dir(path):
    path.mkdir(parents=True, exist_ok=True)


def ensure_config():
    ensure_dir(RUNTIME)
    ensure_dir(LOGS)
    if CONFIG.is_file():
        config = json.loads(CONFIG.read_text(encoding="utf-8"))
    else:
        config = {}

    changed = False
    for key in ("db_password", "jwt_secret", "ai_service_token"):
        if not config.get(key):
            config[key] = secrets.token_urlsafe(48 if key == "jwt_secret" else 36)
            changed = True
    if changed:
        CONFIG.write_text(json.dumps(config, indent=2), encoding="utf-8")
    return config


def release_paths():
    if not RELEASE_POINTER.is_file():
        return JAR, FRONTEND_DIST
    release = Path(RELEASE_POINTER.read_text(encoding="utf-8-sig").strip()).resolve(strict=True)
    if not release.is_relative_to((ROOT / "artifacts/academic-priority").resolve()) or not release.name.startswith("final-build-"):
        raise RuntimeError("Invalid academic release artifact pointer.")
    return release / "target/distribumind-backend-0.1.0.jar", release / "frontend-dist-demo"


def ai_configuration(config):
    sys.path.insert(0, str(ROOT / "AI-Service"))
    try:
        from preflight_ai_config import effective_config, ENV_FILE, is_placeholder, parse_bool
        values = effective_config(ENV_FILE)
    finally:
        sys.path.pop(0)
    mock = parse_bool("AI_MOCK_MODE", values["AI_MOCK_MODE"])
    if mock is None:
        raise RuntimeError("AI_MOCK_MODE must be true or false. Run the AI configuration preflight.")
    token = values["AI_SERVICE_TOKEN"]
    if mock and is_placeholder("AI_SERVICE_TOKEN", token):
        token = config_value(config, "ai_service_token")
    if not mock and any(is_placeholder(key, values[key]) for key in
                        ("AI_SERVICE_TOKEN", "ANTHROPIC_API_KEY", "ANTHROPIC_MODEL")):
        raise RuntimeError("Real Anthropic mode requires a configured key, model, and service token. Run the AI preflight.")
    return {
        "AI_MOCK_MODE": "true" if mock else "false", "AI_SERVICE_TOKEN": token,
        "ANTHROPIC_API_KEY": "" if mock else values["ANTHROPIC_API_KEY"],
        "ANTHROPIC_MODEL": "" if mock else values["ANTHROPIC_MODEL"],
    }


def config_value(config, key):
    return str(config[key])


def port_in_use(port):
    with socket.socket() as probe:
        probe.settimeout(0.25)
        return probe.connect_ex((HOST, port)) == 0


def require_port_free(port, name):
    if port_in_use(port):
        raise RuntimeError(f"{name} port {port} is already in use.")


def wait_http(url, timeout_seconds, name):
    deadline = time.monotonic() + timeout_seconds
    last_error = None
    while time.monotonic() < deadline:
        try:
            with urlopen(url, timeout=2) as response:
                if response.status < 400:
                    return
        except Exception as error:
            last_error = error
        time.sleep(0.25)
    raise RuntimeError(f"{name} did not become ready: {url}. Last error: {last_error}")


def run_pg(tool, config, *args, check=True):
    env = os.environ.copy()
    env["PGPASSWORD"] = config_value(config, "db_password")
    env["PGCLIENTENCODING"] = "UTF8"
    command = [str(PG_BIN / f"{tool}.exe"), *map(str, args)]
    result = subprocess.run(command, input=None, text=True, capture_output=True,
                            env=env, timeout=60)
    if check and result.returncode:
        raise RuntimeError(f"PostgreSQL {tool} failed. See {LOGS / 'postgres.log'}")
    return result


def init_database(config):
    ensure_dir(DEMO_ROOT)
    if (PGDATA / "PG_VERSION").is_file():
        version = (PGDATA / "PG_VERSION").read_text(encoding="ascii").strip()
        if version != "16":
            raise RuntimeError(f"Refusing to reuse PGDATA major {version}; expected PostgreSQL 16.")
        return

    require_port_free(DB_PORT, "PostgreSQL")
    ensure_dir(PGDATA)
    password_file = RUNTIME / "initdb-password.txt"
    password_file.write_text(config_value(config, "db_password"), encoding="utf-8")
    try:
        result = run_pg("initdb", config, "-D", PGDATA, "-U", DB_USER, "-A", "scram-sha-256",
                        "--pwfile", password_file, "-E", "UTF8", "--no-locale")
        if result.returncode:
            raise RuntimeError("PostgreSQL initdb failed.")
    finally:
        if password_file.exists():
            password_file.unlink()


def start_database(config):
    if port_in_use(DB_PORT):
        validate_database(config)
        return
    require_port_free(DB_PORT, "PostgreSQL")
    with (LOGS / "postgres.log").open("ab") as log:
        process = subprocess.Popen([
            str(PG_BIN / "postgres.exe"), "-D", str(PGDATA),
            "-h", HOST, "-p", str(DB_PORT),
        ], stdout=log, stderr=subprocess.STDOUT,
           creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    deadline = time.monotonic() + 30
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError(f"PostgreSQL start failed. See {LOGS / 'postgres.log'}")
        if port_in_use(DB_PORT):
            break
        time.sleep(0.25)
    else:
        raise RuntimeError(f"PostgreSQL did not become ready. See {LOGS / 'postgres.log'}")
    validate_database(config)


def validate_database(config):
    result = run_pg("psql", config, "-XAtq", "-h", HOST, "-p", str(DB_PORT),
                    "-U", DB_USER, "-d", "postgres",
                    "-v", "ON_ERROR_STOP=1",
                    "-c",
                    "SELECT current_database()||'|'||current_user||'|'||inet_server_port()||'|'||current_setting('data_directory')||'|'||substring(version() from 'PostgreSQL ([0-9]+)');")
    text = result.stdout.strip()
    parts = text.split("|")
    if len(parts) != 5:
        raise RuntimeError("Could not validate PostgreSQL identity.")
    db_name, user, port, data_dir, major = parts
    data_path = Path(data_dir).resolve()
    if db_name != "postgres" or user != DB_USER or port != str(DB_PORT) or major != "16":
        raise RuntimeError("PostgreSQL identity validation failed.")
    if data_path != PGDATA.resolve():
        raise RuntimeError(f"Refusing to use unexpected PGDATA: {data_path}")


def ensure_database(config):
    result = run_pg("psql", config, "-XAtq", "-h", HOST, "-p", str(DB_PORT),
                    "-U", DB_USER, "-d", "postgres",
                    "-v", "ON_ERROR_STOP=1",
                    "-c",
                    f"SELECT 1 FROM pg_database WHERE datname='{DB_NAME}';")
    if result.stdout.strip() != "1":
        result = run_pg("createdb", config, "-h", HOST, "-p", str(DB_PORT),
                        "-U", DB_USER, "-T", "template0", DB_NAME)
        if result.returncode:
            raise RuntimeError("Could not create academic demo database.")


def psql_sql(config, sql_file):
    env = os.environ.copy()
    env["PGPASSWORD"] = config_value(config, "db_password")
    env["PGCLIENTENCODING"] = "UTF8"
    command = [
        str(PG_BIN / "psql.exe"), "-XAt", "-h", HOST, "-p", str(DB_PORT),
        "-U", DB_USER, "-d", DB_NAME, "-v", "ON_ERROR_STOP=1", "-f", str(sql_file),
    ]
    result = subprocess.run(command, capture_output=True, text=True, env=env, timeout=180)
    if result.returncode:
        raise RuntimeError(f"Fixture SQL failed. See {LOGS / 'seed.log'}")
    return result.stdout


def write_pid(name, process):
    (RUNTIME / f"{name}.pid").write_text(str(process.pid), encoding="ascii")


def read_pid(name):
    path = RUNTIME / f"{name}.pid"
    if not path.is_file():
        return None
    try:
        return int(path.read_text(encoding="ascii").strip())
    except ValueError:
        return None


def process_alive(pid):
    if not pid:
        return False
    try:
        result = subprocess.run(
            ["tasklist", "/FO", "CSV", "/NH", "/FI", f"PID eq {pid}"],
            capture_output=True, text=True, timeout=10
        )
        return f'"{pid}"' in result.stdout
    except (OSError, subprocess.TimeoutExpired):
        return False


def owned_listener(name, pid, selected_only=False):
    port = {"backend": API_PORT, "frontend": UI_PORT, "ai": AI_PORT}[name]
    sockets = subprocess.run(["netstat", "-ano", "-p", "TCP"], capture_output=True, text=True, timeout=10, check=True)
    if not any(parts[1] == f"{HOST}:{port}" and parts[-1] == str(pid) and parts[-2] == "LISTENING"
               for line in sockets.stdout.splitlines() if len(parts := line.split()) == 5):
        return False
    query = ("(Get-CimInstance Win32_Process -Filter 'ProcessId = " + str(pid) + "').CommandLine")
    powershell = Path(os.environ["SystemRoot"]) / "System32/WindowsPowerShell/v1.0/powershell.exe"
    command = subprocess.run([str(powershell), "-NoProfile", "-Command", query], capture_output=True,
                             text=True, timeout=10, check=True).stdout.replace("\\", "/").lower()
    jar, dist = release_paths()
    if name == "backend":
        return "--spring.profiles.active=phase-e-preview" in command and any(
            value.as_posix().lower() in command for value in ((jar,) if selected_only else (JAR, jar))
        )
    if name == "frontend":
        return "vite/bin/vite.js" in command and any(
            value.as_posix().lower() in command for value in ((dist,) if selected_only else (FRONTEND_DIST, dist))
        )
    return "uvicorn" in command and "app.main:app" in command and f"--port {AI_PORT}" in command


def start_backend(config, ai_env):
    pid = read_pid("backend")
    if pid and process_alive(pid) and port_in_use(API_PORT):
        if not owned_listener("backend", pid, selected_only=True):
            raise RuntimeError("The backend listener does not match the selected release. Stop the owned demo and restart.")
        wait_http(f"http://{HOST}:{API_PORT}/actuator/health", 5, "Backend")
        return
    require_port_free(API_PORT, "Backend")
    jar, _ = release_paths()
    if not jar.is_file():
        raise RuntimeError(f"Reusable backend artifact is missing: {jar}")
    env = os.environ.copy()
    for key in list(env):
        if key.upper().startswith(("DB_", "PG", "SPRING_", "FLYWAY_", "AI_", "JWT_", "SERVER_", "CORS_", "PHASE_E_", "VITE_")):
            env.pop(key, None)
    env.update({
        "DB_URL": f"jdbc:postgresql://{HOST}:{DB_PORT}/{DB_NAME}",
        "DB_USERNAME": DB_USER,
        "DB_PASSWORD": config_value(config, "db_password"),
        "JWT_SECRET": config_value(config, "jwt_secret"),
        "JWT_ACCESS_MINUTES": "30",
        "JWT_REFRESH_DAYS": "7",
        "SERVER_PORT": str(API_PORT),
        "SERVER_ADDRESS": HOST,
        "CORS_ALLOWED_ORIGINS": f"http://{HOST}:{UI_PORT}",
        "AI_SERVICE_BASE_URL": f"http://{HOST}:{AI_PORT}",
        "AI_REQUEST_TIMEOUT_SECONDS": "30",
        "AI_SERVICE_TOKEN": ai_env["AI_SERVICE_TOKEN"],
    })
    with (LOGS / "backend.log").open("ab") as log:
        process = subprocess.Popen([
            shutil_which("java"), "-jar", str(jar),
            "--server.address=" + HOST,
            "--spring.profiles.active=phase-e-preview",
            "--phase-e.mock-otp=true",
            "--phase-e.persistent-demo-otp=true",
        ], cwd=ROOT, env=env, stdout=log, stderr=subprocess.STDOUT,
           creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    write_pid("backend", process)
    wait_http(f"http://{HOST}:{API_PORT}/actuator/health", 60, "Backend")


def start_ai(ai_env):
    pid = read_pid("ai")
    if pid and process_alive(pid) and port_in_use(AI_PORT):
        if not owned_listener("ai", pid):
            raise RuntimeError("AI listener is not owned by the academic demo.")
        with urlopen(f"http://{HOST}:{AI_PORT}/ready", timeout=5) as response:
            expected = "mock" if ai_env["AI_MOCK_MODE"] == "true" else "provider"
            if json.load(response).get("mode") != expected:
                raise RuntimeError("The running AI mode differs from the configuration. Restart the academic demo.")
        return
    require_port_free(AI_PORT, "Demo AI")
    python = choose_python()
    env = os.environ.copy()
    env.update({
        **ai_env,
        "ENVIRONMENT": "development",
        "DEBUG": "false",
        "APP_NAME": "DistribuMind AI Service",
        "APP_VERSION": "1.0.0",
    })
    with (LOGS / "ai.log").open("ab") as log:
        process = subprocess.Popen([
            python, "-B", "-m", "uvicorn", "app.main:app",
            "--host", HOST, "--port", str(AI_PORT),
        ], cwd=ROOT / "AI-Service", env=env, stdout=log, stderr=subprocess.STDOUT,
           creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    write_pid("ai", process)
    wait_http(f"http://{HOST}:{AI_PORT}/ready", 30, "Demo AI")


def build_frontend():
    if RELEASE_POINTER.is_file():
        raise RuntimeError("The selected release frontend artifact is missing.")
    if (FRONTEND_DIST / "index.html").is_file():
        return
    ensure_dir(FRONTEND_DIST)
    env = os.environ.copy()
    env["VITE_API_BASE_URL"] = f"http://{HOST}:{API_PORT}"
    result = subprocess.run([
        shutil_which("npm.cmd"), "run", "build", "--",
        "--outDir", str(FRONTEND_DIST), "--emptyOutDir",
    ], cwd=ROOT / "Frontend", env=env, capture_output=True, text=True, timeout=180)
    if result.returncode:
        raise RuntimeError("Frontend production build failed. See the build log.")


def start_frontend():
    pid = read_pid("frontend")
    if pid and process_alive(pid) and port_in_use(UI_PORT):
        if not owned_listener("frontend", pid, selected_only=True):
            raise RuntimeError("The frontend listener does not match the selected release. Stop the owned demo and restart.")
        wait_http(f"http://{HOST}:{UI_PORT}/login", 5, "Frontend")
        return
    require_port_free(UI_PORT, "Frontend")
    _, dist = release_paths()
    if not (dist / "index.html").is_file():
        build_frontend()
    node = shutil_which("node")
    with (LOGS / "frontend.log").open("ab") as log:
        process = subprocess.Popen([
            node, str(ROOT / "Frontend" / "node_modules" / "vite" / "bin" / "vite.js"),
            "preview", "--outDir", str(dist),
            "--host", HOST, "--port", str(UI_PORT), "--strictPort",
        ], cwd=ROOT / "Frontend", env=os.environ.copy(), stdout=log, stderr=subprocess.STDOUT,
           creationflags=getattr(subprocess, "CREATE_NO_WINDOW", 0))
    write_pid("frontend", process)
    wait_http(f"http://{HOST}:{UI_PORT}/login", 30, "Frontend")


def shutil_which(name):
    from shutil import which
    value = which(name)
    if not value:
        raise RuntimeError(f"Required executable is missing: {name}")
    return value


def choose_python():
    from shutil import which
    for name in ("python", "py"):
        value = which(name)
        if value:
            if name == "py":
                return value
            return value
    raise RuntimeError("Python is unavailable.")


def stop_owned_process(name):
    pid = read_pid(name)
    if not pid:
        return
    if process_alive(pid):
        if not owned_listener(name, pid):
            raise RuntimeError(f"Refusing to stop unverified {name} process.")
        subprocess.run(["taskkill", "/PID", str(pid), "/T", "/F"],
                       capture_output=True, timeout=15, check=True)
    (RUNTIME / f"{name}.pid").unlink(missing_ok=True)


def stop_database(config):
    if not port_in_use(DB_PORT):
        return
    validate_database(config)
    run_pg("pg_ctl", config, "-D", PGDATA, "-m", "fast", "-w", "-t", "30", "stop")


def start():
    config = ensure_config()
    ai_env = ai_configuration(config)
    init_database(config)
    start_database(config)
    ensure_database(config)
    start_backend(config, ai_env)

    seed = ROOT / "verification" / "academic_priority" / "persistent_demo_seed.sql"
    marker = run_pg("psql", config, "-XAtq", "-h", HOST, "-p", str(DB_PORT),
                    "-U", DB_USER, "-d", DB_NAME, "-v", "ON_ERROR_STOP=1",
                    "-c",
                    "SELECT 1 FROM system_settings WHERE key='academic_demo_dataset_v1';")
    if marker.stdout.strip() != "1":
        with (LOGS / "seed.log").open("ab") as log:
            env = os.environ.copy()
            env["PGPASSWORD"] = config_value(config, "db_password")
            env["PGCLIENTENCODING"] = "UTF8"
            result = subprocess.run([
                str(PG_BIN / "psql.exe"), "-XAt", "-h", HOST, "-p", str(DB_PORT),
                "-U", DB_USER, "-d", DB_NAME, "-v", "ON_ERROR_STOP=1", "-f", str(seed),
            ], env=env, stdout=log, stderr=subprocess.STDOUT, timeout=180)
        if result.returncode:
            raise RuntimeError(f"Synthetic demo seed failed. See {LOGS / 'seed.log'}")

    enrich_demo()
    start_ai(ai_env)
    start_frontend()

    print(f"Demo login: http://{HOST}:{UI_PORT}/login")
    print(f"Database: {DB_NAME} on {HOST}:{DB_PORT}")
    print(f"Logs: {LOGS}")


def stop():
    config = ensure_config()
    if port_in_use(DB_PORT):
        validate_database(config)
    for name in ("frontend", "ai", "backend"):
        pid = read_pid(name)
        if process_alive(pid) and not owned_listener(name, pid):
            raise RuntimeError(f"Refusing shutdown because {name} ownership is unverified.")
    stop_owned_process("frontend")
    stop_owned_process("ai")
    stop_owned_process("backend")
    stop_database(config)
    print("Academic demo owned processes stopped.")


def verify():
    config = ensure_config()
    start_database(config)
    ensure_database(config)
    result = run_pg("psql", config, "-XAtq", "-h", HOST, "-p", str(DB_PORT),
                    "-U", DB_USER, "-d", DB_NAME, "-v", "ON_ERROR_STOP=1",
                    "-f", str(ROOT / "verification" / "academic_priority" / "verify_persistent_demo.sql"))
    print(result.stdout)


def backup_demo():
    config = ensure_config()
    validate_database(config)
    ensure_dir(DEMO_ROOT / "backups")
    stamp = time.strftime("%Y%m%dT%H%M%SZ", time.gmtime())
    backup = DEMO_ROOT / "backups" / f"academic_demo_{stamp}.backup"
    env = os.environ.copy()
    env["PGPASSWORD"] = config_value(config, "db_password")
    env["PGCLIENTENCODING"] = "UTF8"
    result = subprocess.run([
        str(PG_BIN / "pg_dump.exe"), "-h", HOST, "-p", str(DB_PORT),
        "-U", DB_USER, "-F", "c", "-f", str(backup), DB_NAME,
    ], env=env, capture_output=True, text=True, timeout=180)
    if result.returncode:
        raise RuntimeError("Academic demo backup failed.")
    print(f"Backup created: {backup}")
    print(f"Backup bytes: {backup.stat().st_size}")


def enrich_demo(database=DB_NAME):
    config = ensure_config()
    start_database(config)
    ensure_database(config)
    seed = ROOT / "verification" / "academic_priority" / "persistent_demo_enrichment_v1.sql"
    env = os.environ.copy()
    env["PGPASSWORD"] = config_value(config, "db_password")
    env["PGCLIENTENCODING"] = "UTF8"
    marker = run_pg("psql", config, "-XAtq", "-h", HOST, "-p", str(DB_PORT),
                    "-U", DB_USER, "-d", database, "-v", "ON_ERROR_STOP=1",
                    "-c",
                    "SELECT 1 FROM system_settings WHERE key='academic_demo_enrichment_v1';")
    if marker.stdout.strip() == "1":
        print(f"Enrichment already applied to {database}; no changes made.")
        return
    with (LOGS / f"enrichment-{database}.log").open("ab") as log:
        result = subprocess.run([
            str(PG_BIN / "psql.exe"), "-XAt", "-h", HOST, "-p", str(DB_PORT),
            "-U", DB_USER, "-d", database, "-v", "ON_ERROR_STOP=1", "-f", str(seed),
        ], env=env, stdout=log, stderr=subprocess.STDOUT, timeout=300)
    if result.returncode:
        raise RuntimeError(f"Academic demo enrichment failed for {database}.")
    print(f"Enrichment applied to {database}.")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=("start", "stop", "verify", "ensure-config", "backup", "enrich"))
    parser.add_argument("--database", default=DB_NAME)
    args = parser.parse_args()
    if args.action == "ensure-config":
        ensure_config()
    elif args.action == "start":
        start()
    elif args.action == "stop":
        stop()
    elif args.action == "backup":
        backup_demo()
    elif args.action == "enrich":
        enrich_demo(args.database)
    else:
        verify()


if __name__ == "__main__":
    raise SystemExit(main())
