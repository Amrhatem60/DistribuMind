"""Run or preview the OR workspace on a fresh PostgreSQL 16 priority cluster."""

from argparse import ArgumentParser
from base64 import b64decode
from pathlib import Path
from time import monotonic, sleep
from uuid import uuid4
from zipfile import ZipFile
import json
import os
import secrets
import shutil
import socket
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
ARTIFACTS = ROOT / "artifacts/academic-priority"
DB_NAME = "academic_priority"
DB_USER = "academic_priority"
DB_PORT, API_PORT, UI_PORT, CHROME_PORT = 55489, 18889, 15889, 19889
HOST = "127.0.0.1"
API, UI = f"http://{HOST}:{API_PORT}", f"http://{HOST}:{UI_PORT}"
SOLVE = "/api/v1/optimization/solve"
ROUTE = "/operations-research"
MANAGER, FINANCE = "or-manager@example.test", "or-finance@example.test"
WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0)


def require(check, message):
    if not check:
        raise RuntimeError(message)


def launch(run, name, command, env, cwd=ROOT):
    with (run / f"{name}.log").open("wb") as log:
        return subprocess.Popen(command, cwd=cwd, env=env, stdout=log, stderr=subprocess.STDOUT,
                                creationflags=WINDOW)


def verify_package(jar, additional_versions=()):
    migrations = ROOT / "Backend/src/main/resources/db/migration"
    prefix = "BOOT-INF/classes/db/migration/"
    with ZipFile(jar) as archive:
        entries = [name for name in archive.namelist() if name.startswith(prefix + "V") and name.endswith(".sql")]
        versions = sorted(int(Path(name).name.split("__")[0][1:]) for name in entries)
        require(versions == [*range(1, 40), *additional_versions], "Unexpected or reserved migration in package")
        for name in entries:
            require(archive.read(name) == (migrations / Path(name).name).read_bytes(),
                    f"Packaged migration differs from source: {Path(name).name}")


def fixtures(sql, password):
    manager, finance, keeper, warehouse, unit, category, product = (str(uuid4()) for _ in range(7))
    sql(f"""BEGIN;
        CREATE EXTENSION IF NOT EXISTS pgcrypto;
        INSERT INTO users(id,full_name,email,password_hash) VALUES
          ('{manager}','OR Demo Manager','{MANAGER}',crypt('{password}',gen_salt('bf'))),
          ('{finance}','OR Demo Finance','{FINANCE}',crypt('{password}',gen_salt('bf'))),
          ('{keeper}','OR Demo Warehouse','or-warehouse@example.test',crypt('{password}',gen_salt('bf')));
        INSERT INTO user_roles SELECT '{manager}',id FROM roles WHERE name='MANAGER';
        INSERT INTO user_roles SELECT '{finance}',id FROM roles WHERE name='FINANCE';
        INSERT INTO user_roles SELECT '{keeper}',id FROM roles WHERE name='WAREHOUSE';
        INSERT INTO warehouses(id,code,name,address,created_at,updated_at)
          VALUES ('{warehouse}','OR-DEMO','Demonstration warehouse','Synthetic address',now(),now());
        INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
          VALUES ('{warehouse}','{keeper}','PRIMARY_MANAGER','{manager}','Disposable OR fixture');
        UPDATE warehouses SET operational_active=true WHERE id='{warehouse}';
        INSERT INTO units(id,code,name) VALUES ('{unit}','EA','Each');
        INSERT INTO categories(id,name) VALUES ('{category}','OR demonstration');
        INSERT INTO products(id,sku,name,unit_id,category_id) VALUES ('{product}','OR-DEMO-SKU','Sample item','{unit}','{category}');
        INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,avg_cost,avg_cost_known,valuation_state,known_value)
          VALUES (gen_random_uuid(),'{product}','{warehouse}',120,now(),12,true,'KNOWN',1440);
        COMMIT;""")
    return product


def operational_fingerprint(sql):
    return sql("""SELECT md5(concat(
        (SELECT jsonb_agg(to_jsonb(s) ORDER BY id) FROM stock_balances s),
        (SELECT count(*) FROM stock_movements), (SELECT count(*) FROM sales_orders),
        (SELECT count(*) FROM invoices), (SELECT count(*) FROM delivery_plans)
    ));""")


def smoke(run, env, password, product, sql, support):
    chrome = Path(os.environ["ProgramFiles"]) / "Google/Chrome/Application/chrome.exe"
    process = launch(run, "chrome", [str(chrome), "--headless=new", "--disable-gpu", "--no-first-run",
                     "--remote-debugging-address=127.0.0.1", f"--remote-debugging-port={CHROME_PORT}",
                     f"--user-data-dir={run / 'chrome'}", "about:blank"], env)
    browser = None
    try:
        before = operational_fingerprint(sql)
        support.wait_http(support.CHROME + "/json/list", process, "Chrome")
        browser = support.Browser()
        sessions = [support.http.api("POST", "/auth/login", body={"email": email, "password": password})[1]
                    for email in (MANAGER, FINANCE)]
        manager, finance = (session["accessToken"] for session in sessions)
        demo = {
            "type": "TRANSPORTATION", "quantityUnit": "units", "objectiveUnit": "EGP",
            "allocation": {"integer": True,
                           "sources": [{"name": name, "capacity": supply} for name, supply
                                       in (("Cairo", 200), ("Giza", 400), ("Alexandria", 1000))],
                           "demands": [{"name": "Hub", "quantity": 500}],
                           "routes": [{"name": name, "source": name, "demand": "Hub", "unitCost": cost}
                                      for name, cost in (("Cairo", 5), ("Giza", 7), ("Alexandria", 12))]},
            "baseline": {"Cairo": 0, "Giza": 0, "Alexandria": 500},
        }
        support.http.api("POST", SOLVE, body=demo, expected=(401,))
        support.http.api("POST", SOLVE, finance, demo, (403,))
        response = support.http.api("POST", SOLVE, manager, demo)[1]
        assert response["status"] == "OPTIMAL" and response["objective"] == 3100
        assert [row["quantity"] for row in response["assignments"]] == [200, 300, 0]
        assert response["comparison"]["baselineObjective"] == 6000
        assert abs(response["comparison"]["improvementPercent"] - 48.3333333333) < 1e-8
        invalid = support.http.api("POST", SOLVE, manager, {**demo, "quantityUnit": ""}, (400,))[1]
        assert invalid["status"] == "INVALID_INPUT"
        currency = support.http.api("POST", SOLVE, manager, {**demo, "objectiveUnit": "units"}, (400,))[1]
        assert currency["status"] == "INVALID_INPUT"
        wrong_type = support.http.api("POST", SOLVE, manager, {**demo, "type": 1}, (400,))[1]
        assert wrong_type["status"] == "INVALID_INPUT"
        too_large = support.http.api("POST", SOLVE, manager, {**demo, "quantityUnit": "x" * (256 * 1024)}, (413,))[1]
        assert too_large["status"] == "INVALID_INPUT"

        browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=1080, deviceScaleFactor=1, mobile=False)
        browser.go("/login")
        browser.field('input[name="email"]', MANAGER, "form")
        browser.field("#account-password", password, "form")
        browser.button("Sign in", "form")
        selector = f'nav a[href="{ROUTE}"]'
        browser.expect(f"Boolean(document.querySelector({json.dumps(selector)}))", "Manager navigation")
        browser.js(f"document.querySelector({json.dumps(selector)}).click()")
        browser.button("Load demonstration")
        browser.button("Solve scenario")
        output = ".or-output"
        for text in ("Optimal", "3,100 EGP", "6,000 EGP", "48.33%", "Constraint utilization"):
            browser.expect(browser.has(text, output), text)
        shot(browser, run, "transportation")
        browser.js("window.scrollTo(0,0)")
        shot(browser, run, "workspace")
        browser.call("Emulation.setDeviceMetricsOverride", width=390, height=844, deviceScaleFactor=1, mobile=True)
        try:
            browser.expect("innerWidth === 390 && document.documentElement.scrollWidth <= 390 && "
                           "document.querySelector('.sidebar').getBoundingClientRect().right <= 1",
                           "Mobile navigation closed with no horizontal page overflow at 390px")
        except AssertionError:
            size = browser.js("""({
                inner: innerWidth, scroll: document.documentElement.scrollWidth,
                viewport: visualViewport.width, sidebar: document.querySelector('.sidebar').getBoundingClientRect().right
            })""")
            raise AssertionError(f"Unexpected mobile dimensions: {size}") from None
        browser.js("document.querySelector('.or-output').scrollIntoView()")
        shot(browser, run, "mobile")
        browser.call("Emulation.clearDeviceMetricsOverride")

        browser.field('[aria-label="Required quantity 1"]', "1601", "form")
        browser.button("Solve scenario")
        browser.expect(browser.has("Infeasible", output), "Insufficient supply")
        browser.field('[aria-label="Required quantity 1"]', "-1", "form")
        browser.button("Solve scenario")
        browser.expect(browser.has("must be nonnegative", output), "Server validation error")

        browser.field(".or-fields label:first-child select", "EOQ", "form")
        browser.button("Load demonstration")
        browser.call("Network.enable")
        browser.call("Network.setBlockedURLs", urls=[API + SOLVE])
        browser.button("Solve scenario")
        browser.expect(browser.has("Unable to reach the optimization service", output), "Network error")
        browser.call("Network.setBlockedURLs", urls=[])
        browser.button("Solve scenario")
        browser.expect(browser.has("1,000", output), "EOQ quantity and retry")
        browser.expect(browser.has("2,000 EGP / year", output), "EOQ objective")

        for model, objective in (("LINEAR", "420 EGP"), ("RESOURCE", "2,960 EGP"), ("WAREHOUSE", "320 EGP")):
            browser.field(".or-fields label:first-child select", model, "form")
            browser.button("Load demonstration")
            browser.button("Solve scenario")
            browser.expect(browser.has("Optimal", output), model + " status")
            browser.expect(browser.has(objective, output), model + " objective")

        browser.js("document.querySelector('.or-import summary').click()")
        browser.field('[aria-label="Find product by name or SKU"]', "OR-DEMO-SKU", "form")
        browser.button("Find product")
        browser.field('[aria-label="ERP product"]', product, "form")
        browser.button("Start from stock")
        browser.expect(browser.has("Started from OR-DEMO-SKU"), "Stock snapshot provenance")
        browser.expect('document.querySelector(\'[aria-label="Available stock 1"]\').value === "120"', "ERP available stock")

        browser.actor(sessions[1], ROUTE)
        browser.expect(browser.has("requires the Manager role"), "Finance route denial")
        assert not browser.js(f"Boolean(document.querySelector({json.dumps(selector)}))")
        assert operational_fingerprint(sql) == before, "The OR smoke changed operational records"
        print("PASS API access, five models, validation, network retry, ERP stock, and desktop/mobile browser", flush=True)
        (run / "result.json").write_text(json.dumps({
            "transportation": response, "eoqQuantity": 1000, "eoqAnnualCost": 2000,
            "access": {"anonymous": 401, "finance": 403, "manager": 200},
            "browser": ["manager login", "transportation", "responsive layout", "infeasibility", "invalid input",
                        "network recovery", "EOQ", "linear programming", "resource allocation", "warehouse allocation",
                        "ERP stock import", "finance denial"],
            "operationalFingerprintPreserved": True, "migration": 39,
        }, indent=2), encoding="utf-8")
    finally:
        if browser:
            browser.socket.close()
        process.terminate()
        process.wait(timeout=15)


def shot(browser, run, name):
    screenshot = browser.call("Page.captureScreenshot", format="png")
    (run / f"{name}.png").write_bytes(b64decode(screenshot["data"]))


def main(phase=None):
    global DB_PORT, API_PORT, UI_PORT, CHROME_PORT, API, UI
    parser = ArgumentParser(description=__doc__)
    parser.add_argument("--preview", action="store_true", help="Serve preview until Ctrl+C")
    parser.add_argument("--pg-bin", type=Path, default=ARTIFACTS / "dependencies/pg16/pgsql/bin")
    if phase:
        parser.add_argument("--fresh", action="store_true", help="Verify a fresh install instead of a populated V39 upgrade")
        parser.add_argument("--regression", action="store_true", help="Also run ERP PostgreSQL integration tests")
    if phase and getattr(phase, "ALTERNATE_PORTS", False):
        parser.add_argument("--alternate-ports", action="store_true", help="Use the separate BI loopback ports")
    args = parser.parse_args()
    alternate = getattr(args, "alternate_ports", False)
    formulation = phase and getattr(phase, "FORMULATION_VERIFICATION", False)
    if formulation:
        require(args.fresh and not args.preview and not args.regression, "Use --fresh for isolated formulation verification")
        DB_PORT, API_PORT, UI_PORT, CHROME_PORT = 55491, 18891, 15891, 19891
        API, UI = f"http://{HOST}:{API_PORT}", f"http://{HOST}:{UI_PORT}"
    elif alternate:
        DB_PORT, API_PORT, UI_PORT, CHROME_PORT = 55490, 18890, 15890, 19890
        API, UI = f"http://{HOST}:{API_PORT}", f"http://{HOST}:{UI_PORT}"

    require(ROOT.name == "DistribuMind-Priority" or
            (ROOT.name == "DistribuMind-Next" and getattr(phase,"STAGE_ONE_ISOLATED",False)
             and (DB_PORT,API_PORT,UI_PORT,CHROME_PORT)==(55506,18906,15906,19906)),
            "Run from the authorized isolated verification worktree")
    pointer = getattr(phase, "BUILD_POINTER", "phase-e-build.txt") if phase else "current-run.txt"
    build = Path((ARTIFACTS / pointer).read_text(encoding="utf-8-sig").strip()).resolve(strict=True)
    require(build.is_relative_to(ARTIFACTS.resolve()), "Build must be inside priority artifacts")
    jar = build / "target/distribumind-backend-0.1.0.jar"
    dist = build / ("frontend-dist-alternate" if alternate else "frontend-dist")
    require((dist / "index.html").is_file(), "Build the frontend with the isolated API URL")
    versions = getattr(phase, "ADDITIONAL_VERSIONS", (44, 45)) if phase else ()
    verify_package(jar, versions)
    for port in (DB_PORT, API_PORT, UI_PORT, *((CHROME_PORT,) if not args.preview else ())):
        with socket.socket() as listener:
            listener.bind((HOST, port))

    sys.path.insert(0, str(ROOT / "verification/phase30b"))
    import transfer_smoke as support

    support.CHROME = f"http://{HOST}:{CHROME_PORT}"
    support.browser_tools.UI = UI
    support.http.ORIGIN = API
    prefix = getattr(phase, "RUN_PREFIX", "phase-e-verify-") if phase else "verification-"
    run = ARTIFACTS / (prefix + uuid4().hex[:10])
    run.mkdir()
    database_root = ARTIFACTS / "databases"
    database_root.mkdir(exist_ok=True)
    data = (database_root / run.name).resolve()
    require(data.is_relative_to(ARTIFACTS.resolve()) and not data.exists(), "Expected a fresh priority database")
    env = {key: value for key, value in os.environ.items()
           if not key.upper().startswith(("DB_", "PG", "SPRING_", "FLYWAY_", "AI_", "JWT_", "VITE_", "SERVER_", "CORS_", "PHASE_E_", "E_TEST_", "B3_", "INVOICE_"))
           and key.upper() not in {"JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS", "JDK_JAVA_OPTIONS", "DEBUG", "TRACE"}}
    db_password, login_password = secrets.token_urlsafe(24), secrets.token_urlsafe(24)
    jdbc = f"jdbc:postgresql://{HOST}:{DB_PORT}/{DB_NAME}"
    env.update(DB_URL=jdbc, DB_USERNAME=DB_USER, DB_PASSWORD=db_password, JWT_SECRET=secrets.token_hex(48),
               SERVER_PORT=str(API_PORT), SERVER_ADDRESS=HOST, CORS_ALLOWED_ORIGINS=UI,
               AI_SERVICE_BASE_URL="http://127.0.0.1:1", AI_SERVICE_TOKEN="")
    if phase and hasattr(phase, "configure_environment"):
        phase.configure_environment(run, env)

    def pg(tool, *parameters, statement=None):
        execution = subprocess.run([str(args.pg_bin / f"{tool}.exe"), *parameters], input=statement, text=True,
                                   encoding="utf-8", errors="replace", capture_output=True, timeout=40,
                                   creationflags=WINDOW, env={**env, "PGPASSWORD": db_password, "PGCLIENTENCODING": "UTF8"})
        if execution.returncode:
            safe_error = execution.stderr.replace(login_password, "[redacted]").replace(db_password, "[redacted]")
            (run / f"{tool}-error.log").write_text(safe_error, encoding="utf-8")
            raise RuntimeError(f"{tool} failed. See {run}.")
        return execution.stdout.strip()

    def sql(statement):
        return pg("psql", "-XAtqw", "-v", "ON_ERROR_STOP=1", "-h", HOST, "-p", str(DB_PORT),
                  "-U", DB_USER, "-d", DB_NAME, statement=statement)

    print("Evidence directory", run, flush=True)
    require(pg("postgres", "--version").startswith("postgres (PostgreSQL) 16."), "PostgreSQL 16 is required")
    password_file = run / "initdb-password.txt"
    password_file.write_text(db_password, encoding="utf-8")
    try:
        pg("initdb", "-D", str(data), "-U", DB_USER, "-A", "scram-sha-256", "--pwfile", str(password_file),
           "-E", "UTF8", "--no-locale")
    finally:
        password_file.unlink()
    processes = []
    database = launch(run, "postgres", [str(args.pg_bin / "postgres.exe"), "-D", str(data),
                      "-h", HOST, "-p", str(DB_PORT)], env)
    try:
        if phase and hasattr(phase, "start_services"):
            processes.extend(phase.start_services(run, env, support))
        deadline = monotonic() + 25
        while True:
            require(database.poll() is None and monotonic() < deadline, f"PostgreSQL did not start. See {run}.")
            try:
                with socket.create_connection((HOST, DB_PORT), timeout=1):
                    break
            except OSError:
                sleep(0.3)
        pg("createdb", "-h", HOST, "-p", str(DB_PORT), "-U", DB_USER, DB_NAME)
        name, user, port, directory, version, history = sql(
            "SELECT current_database(),current_user,inet_server_port(),current_setting('data_directory'),"
            "current_setting('server_version_num'),to_regclass('public.flyway_schema_history') IS NULL;"
        ).split("|")
        require((name, user, port, Path(directory).resolve(), version[:2], history)
                == (DB_NAME, DB_USER, str(DB_PORT), data, "16", "t"), "Unexpected priority database identity")
        restore = getattr(phase, "restore_disposable", None)
        if restore:
            restore(run, pg, sql)
        def start_backend(name, package, settings=()):
            process = launch(run, name, [shutil.which("java"), "-jar", str(package),
                             "--server.address=127.0.0.1", *settings], env)
            processes.append(process)
            support.wait_http(API + "/actuator/health", process, name)
            return process

        upgraded = phase and (not args.preview or getattr(phase, "PREVIEW_POPULATED", False)) and not args.fresh
        if upgraded:
            product, original, fixture = phase.prepare_upgrade(sql, start_backend, login_password, support)
        if phase:
            backend = start_backend("backend", jar)
            if upgraded:
                phase.verify_original(sql, original)
            phase.check_legacy_login(sql, support, login_password, bool(upgraded))
            if not formulation and getattr(phase, "MOCK_OTP", True):
                backend.terminate()
                backend.wait(timeout=20)
                env.update(PHASE_E_BOOTSTRAP_EMAIL=phase.SUPER, PHASE_E_BOOTSTRAP_SECRET=login_password)
                start_backend("backend-mock", jar, ("--spring.profiles.active=phase-e-preview",
                              "--phase-e.mock-otp=true", "--phase-e.stock-alert-initial-delay-ms=3000",
                              "--phase-e.stock-alert-delay-ms=3000") if not args.preview else
                              ("--spring.profiles.active=phase-e-preview", "--phase-e.mock-otp=true"))
                env.pop("PHASE_E_BOOTSTRAP_SECRET", None)
                env.pop("PHASE_E_BOOTSTRAP_EMAIL", None)
        else:
            start_backend("backend", jar)
        expected = ",".join(map(str, [*range(1, 40), *versions]))
        require(sql("SELECT string_agg(version, ',' ORDER BY installed_rank) FROM flyway_schema_history WHERE success")
                == expected, "Unexpected successful Flyway versions")
        if not upgraded:
            product = None if restore else fixtures(sql, login_password)
        if phase and not upgraded:
            fixture = phase.add_fixtures(sql, login_password, product)
        if phase and (args.preview or args.fresh) and hasattr(phase, "populate_preview"):
            phase.populate_preview(sql, fixture, run)
        frontend = launch(run, "frontend", [shutil.which("node"), str(ROOT / "Frontend/node_modules/vite/bin/vite.js"),
                          "preview", "--outDir", str(dist), "--host", HOST, "--port", str(UI_PORT), "--strictPort"],
                          env, cwd=ROOT / "Frontend")
        processes.append(frontend)
        support.wait_http(UI + "/login", frontend, "Frontend")
        if args.preview:
            if phase and hasattr(phase, "preview_instructions"):
                phase.preview_instructions(run)
            elif phase:
                print("Open", UI + "/login", "\nDemo accounts:", phase.SUPER, phase.ADMIN, MANAGER,
                      "\nUse the Mock OTP code displayed during sign-in. Press Ctrl+C to stop.", flush=True)
            else:
                login = run / "preview-login.txt"
                login.write_text(f"Email: {MANAGER}\nPassword: {login_password}\n", encoding="utf-8")
                print("Open", UI + ROUTE, "\nManager login file", login, "\nPress Ctrl+C to stop the preview.", flush=True)
            watched = [process for process in processes if process.poll() is None]
            while all(process.poll() is None for process in watched):
                if phase and hasattr(phase, "check_resources"):
                    phase.check_resources(run, "preview running")
                    sleep(5)
                else:
                    sleep(1)
            raise RuntimeError(f"A preview process stopped. See {run}.")
        if phase:
            try:
                phase.smoke(run, env, sql, support, fixture, original if upgraded else None)
            finally:
                if args.regression:
                    if getattr(phase, "STOP_APP_BEFORE_REGRESSION", False):
                        for process in reversed(processes):
                            if process.poll() is None:
                                process.terminate()
                                process.wait(timeout=15)
                    phase.regression(run, env, build, data, args.pg_bin, db_password)
        else:
            smoke(run, env, login_password, product, sql, support)
    finally:
        for process in reversed(processes):
            if process.poll() is None:
                process.terminate()
                process.wait(timeout=15)
        if database.poll() is None:
            pg("pg_ctl", "-D", str(data), "-m", "fast", "-w", "-t", "20", "stop")
            database.wait(timeout=10)


if __name__ == "__main__":
    try:
        main()
    except KeyboardInterrupt:
        pass
