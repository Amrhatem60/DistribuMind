"""Isolated authenticated API and browser smoke for the approved B2 workflow."""

from base64 import b64decode
import json
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import sys
from time import monotonic, sleep
from urllib.request import urlopen
from uuid import uuid4
from zipfile import ZipFile

from websocket import create_connection

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "verification/phase30a"))
import receiving_browser as browser_tools
import warehouse_api as http

http.ORIGIN = "http://127.0.0.1:18862"
browser_tools.UI = "http://127.0.0.1:15862"
CHROME = "http://127.0.0.1:19862"
DB_PORT = 55472
DB = "phase30b_b2_smoke"
TARGET_VERSION = 35
ROLE = "phase30b_b2"
WINDOW = getattr(subprocess, "CREATE_NO_WINDOW", 0)
API = "/api/v1/inventory/transfers"
NODE = shutil.which("node")
JAVA = shutil.which("java")
DOCKER = shutil.which("docker")
CHROME_EXE = Path(os.environ["ProgramFiles"]) / "Google/Chrome/Application/chrome.exe"


class Browser(browser_tools.Browser):
    def __init__(self):
        with urlopen(CHROME + "/json/list", timeout=5) as response:
            page = next(row for row in json.load(response) if row["type"] == "page")
        endpoint = page["webSocketDebuggerUrl"]
        assert endpoint.startswith(CHROME.replace("http://", "ws://", 1) + "/devtools/page/")
        self.socket = create_connection(endpoint, timeout=10, suppress_origin=True)
        self.sequence = 0


def wait_http(url, process, label, seconds=75):
    end = monotonic() + seconds
    while monotonic() < end:
        if process is not None and process.poll() is not None:
            raise RuntimeError(f"{label} stopped before readiness")
        try:
            with urlopen(url, timeout=1) as response:
                if response.status == 200:
                    return
        except OSError:
            sleep(0.5)
    raise RuntimeError(f"{label} did not become ready")


def verify_ports():
    for port in (18862, 15862, 19862, DB_PORT):
        with socket.socket() as listener:
            try:
                listener.bind(("127.0.0.1", port))
            except OSError:
                raise RuntimeError(f"Reserved B2 verification port {port} is already in use") from None


def sql(container, statement):
    if isinstance(container, Path):
        return native_command(
            container, "psql", "-XqAtw", "-v", "ON_ERROR_STOP=1",
            "-h", "127.0.0.1", "-p", str(DB_PORT), "-U", ROLE, "-d", DB, statement=statement,
        )
    result = subprocess.run(
        [DOCKER, "exec", "-i", container, "psql", "-XqAt", "-v", "ON_ERROR_STOP=1", "-U", ROLE, "-d", DB],
        input=statement, text=True, capture_output=True, timeout=20, creationflags=WINDOW,
    )
    if result.returncode:
        raise RuntimeError("Isolated B2 fixture SQL failed")
    return result.stdout.strip()


def native_command(bin_dir, tool, *args, statement=None):
    environment = {name: value for name, value in os.environ.items() if not name.startswith("PG")}
    result = subprocess.run(
        [str(bin_dir / (tool + ".exe")), *args], input=statement, text=True,
        capture_output=True, timeout=35, creationflags=WINDOW, env=environment,
    )
    if result.returncode:
        raise RuntimeError(f"Disposable PostgreSQL {tool} failed")
    return result.stdout.strip()


def native_cluster(bin_dir, client_dir, artifact):
    version = native_command(bin_dir, "postgres", "--version")
    major = os.environ.get("B2_NATIVE_PG_MAJOR", "16")
    if major not in ("16", "17") or not version.startswith(f"postgres (PostgreSQL) {major}."):
        raise RuntimeError("Native verification PostgreSQL version does not match the requested verification major")
    data = artifact / "pgdata"
    native_command(bin_dir, "initdb", "-D", str(data), "-U", ROLE, "-A", "trust", "-E", "UTF8", "--no-locale")
    with (artifact / "postgres.log").open("wb") as log:
        process = subprocess.Popen(
            [str(bin_dir / "postgres.exe"), "-D", str(data), "-h", "127.0.0.1", "-p", str(DB_PORT)],
            stdout=log, stderr=subprocess.STDOUT, creationflags=WINDOW,
            env={name: value for name, value in os.environ.items() if not name.startswith("PG")},
        )
    try:
        end = monotonic() + 20
        while monotonic() < end:
            if process.poll() is not None:
                raise RuntimeError("Native PostgreSQL stopped before readiness")
            try:
                native_command(client_dir, "pg_isready", "-h", "127.0.0.1", "-p", str(DB_PORT))
                break
            except RuntimeError:
                sleep(0.5)
        else:
            raise RuntimeError("Native PostgreSQL readiness failed")
        native_command(client_dir, "createdb", "-h", "127.0.0.1", "-p", str(DB_PORT), "-U", ROLE, DB)
        identity = sql(client_dir, "SELECT current_database(),current_user,inet_server_port(),current_setting('data_directory')")
        name, actor, port, directory = identity.split("|")
        if (name, actor, int(port), Path(directory).resolve()) != (DB, ROLE, DB_PORT, data.resolve()):
            raise RuntimeError("Unexpected native PostgreSQL target")
    except Exception:
        if process.poll() is None:
            native_command(bin_dir, "pg_ctl", "stop", "-D", str(data), "-m", "fast", "-w", "-t", "20")
            process.wait(timeout=10)
        raise
    print("Verified isolated native database:", version)
    return data, process


def docker_cluster(signature, env, password):
    container = "distribumind-b2-smoke-" + signature
    created = subprocess.run([DOCKER, "run", "--pull", "never", "-d", "--name", container,
                              "-p", f"127.0.0.1:{DB_PORT}:5432", "-e", f"POSTGRES_USER={ROLE}",
                              "-e", f"POSTGRES_DB={DB}", "-e", "POSTGRES_PASSWORD", "postgres:16"],
                             capture_output=True, text=True, timeout=20, env=env | {"POSTGRES_PASSWORD": password})
    if created.returncode:
        raise RuntimeError("Disposable PostgreSQL container failed to start")
    return created.stdout.strip()


def fixtures(container, signature):
    identity = sql(container, """SELECT current_database() || '|' || current_user || '|' ||
        (SELECT max(version::integer) FROM flyway_schema_history WHERE success)""")
    assert identity == f"{DB}|{ROLE}|{TARGET_VERSION}"
    sql(container, "CREATE EXTENSION IF NOT EXISTS pgcrypto")
    password = secrets.token_urlsafe(24)
    actors = {}
    for name, roles in {
        "source": ["WAREHOUSE", "MANAGER"], "staff": ["WAREHOUSE"],
        "destination": ["WAREHOUSE"], "peer": ["WAREHOUSE", "FINANCE"],
    }.items():
        actor = str(uuid4())
        email = f"{name}-{signature}@phase30b-b2.test"
        quoted_roles = ",".join(f"'{role}'" for role in roles)
        sql(container, f"""INSERT INTO users(id,full_name,email,password_hash)
            VALUES ('{actor}','B2 fixture {name}','{email}',crypt('{password}',gen_salt('bf')));
            INSERT INTO user_roles SELECT '{actor}',id FROM roles WHERE name IN ({quoted_roles});""")
        actors[name] = (actor, http.api("POST", "/auth/login", body={"email": email, "password": password})[1])
    source, destination, category, unit, product = [str(uuid4()) for _ in range(5)]
    source_actor, destination_actor, staff = [actors[name][0] for name in ("source", "destination", "staff")]
    sql(container, f"""
        BEGIN;
        INSERT INTO warehouses(id,code,name,address,active,created_at,updated_at) VALUES
            ('{source}','B2SRC','B2 source','Fixture',true,now(),now()),
            ('{destination}','B2DST','B2 destination','Fixture',true,now(),now());
        INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason) VALUES
            ('{source}','{source_actor}','PRIMARY_MANAGER','{source_actor}','B2 isolated fixture'),
            ('{source}','{staff}','MEMBER','{source_actor}','B2 isolated fixture'),
            ('{destination}','{destination_actor}','PRIMARY_MANAGER','{source_actor}','B2 isolated fixture');
        UPDATE warehouses SET operational_active=true WHERE id IN ('{source}','{destination}');
        INSERT INTO categories(id,name) VALUES ('{category}','B2 fixture category');
        INSERT INTO units(id,code,name,allows_decimal) VALUES ('{unit}','B2UNIT','B2 pieces',false);
        INSERT INTO products(id,sku,name,category_id,unit_id) VALUES ('{product}','B2SKU','B2 product','{category}','{unit}');
        INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,avg_cost,avg_cost_known,valuation_state,known_value,updated_at)
            VALUES (gen_random_uuid(),'{product}','{source}',100,10,true,'KNOWN',1000,now());
        COMMIT;""")
    return actors, source, destination, product


def smoke(container, artifact, signature):
    actors, source, destination, product = fixtures(container, signature)
    token = lambda name: actors[name][1]["accessToken"]
    browser = Browser()
    try:
        browser.go("/login")
        browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=1000, deviceScaleFactor=1, mobile=False)
        data = {"sourceWarehouseId": source, "destinationWarehouseId": destination,
                "items": [{"productId": product, "quantity": 40}], "notes": "B2 signed fixture"}
        transfer = http.api("POST", API, token("staff"), data, (201,))[1]
        endpoint = API + "/" + transfer["id"]
        item = transfer["items"][0]["id"]

        def actor(name):
            browser.actor(actors[name][1], "/inventory")
            browser.button("Transfers")

        def action(name, button, fields=()):
            actor(name)
            browser.button(button, "tbody tr", "B2 source")
            for selector, value in fields:
                browser.field(selector, value)
            browser.button(button, browser_tools.DIALOG)
            browser.saved()
            return http.api("GET", endpoint, token(name))[1]

        def posting(path, name, body, expect=(200,)):
            return http.api("POST", endpoint + "/commands/" + path, token(name), body, expect)[1]

        http.api("GET", endpoint, token("peer"), expected=(404,))
        action("staff", "Reserve stock")
        request = {"commandId": str(uuid4()), "revision": 1}
        posting("RELEASE", "staff", request, (404,))
        action("source", "Approve release")
        action("staff", "Dispatch transfer", (('[name="custodian"]', "B2 fixture courier"),
                                               ('[name="evidence"]', "Signed isolated handover")))
        state = action("destination", "Receive transfer", ((f'[name="qty-{item}"]', "38"),
                                                           ('[name="evidence"]', "Signed physical receipt of 38")))
        assert state["status"] == "IN_TRANSIT"
        assert state["custody"][0]["remainingQuantity"] == 2 and state["custody"][0]["remainingValue"] == 20
        browser.button("Transfer details", "tbody tr", "B2 source")
        browser.expect(browser.has("B2 fixture courier", browser_tools.DIALOG), "Custody evidence in browser")
        browser.expect(browser.has("EGP 20", browser_tools.DIALOG), "Residual value in browser")
        png = browser.call("Page.captureScreenshot", format="png")["data"]
        (artifact / "partial-custody.png").write_bytes(b64decode(png))
        original = next(e["evidence"] for e in state["history"] if e["action"] == "RECEIVE")
        posting("RECEIVE", "peer", original, (404,))
        replay = posting("RECEIVE", "destination", original)
        assert replay["custody"][0]["remainingQuantity"] == 2
        diff = dict(original, evidence="Changed receipt evidence")
        posting("RECEIVE", "destination", diff, (409,))
        action("destination", "Receive transfer", ((f'[name="qty-{item}"]', "2"),
                                                   ('[name="evidence"]', "Signed final physical receipt")))
        final = action("source", "Close transfer", (('[name="evidence"]', "Custody reconciled"),))
        assert final["status"] == "CLOSED" and final["custody"][0]["remainingValue"] == 0
        audit = sql(container, f"""SELECT count(*) FROM audit_events
            WHERE entity_id='{transfer["id"]}' AND action='STOCK_TRANSFER_RECEIVE'""")
        assert audit == "2", audit
        source_value, dest_value = sql(container, f"""SELECT
            sum(known_value) FILTER(WHERE warehouse_id='{source}') || '|' ||
            sum(known_value) FILTER(WHERE warehouse_id='{destination}') FROM stock_balances WHERE product_id='{product}'""").split("|")
        assert source_value == "600.000000" and dest_value == "400.000000"

        damaged = http.api("POST", API, token("staff"),
                           data | {"items": [{"productId": product, "quantity": 10}]}, (201,))[1]
        endpoint = API + "/" + damaged["id"]
        item = damaged["items"][0]["id"]

        def fresh(path, name, **fields):
            return posting(path, name, {"commandId": str(uuid4()), "revision": 1, **fields})

        fresh("RESERVE", "staff")
        fresh("RELEASE", "source")
        fresh("DISPATCH", "staff", custodian="B2 fixture courier", evidence="Signed discrepancy fixture handover")
        state = action("destination", "Receive transfer", (
            (f'[name="qty-{item}"]', "8"), (f'[name="reject-{item}"]', "2"),
            ('[name="kind"]', "DAMAGED"), ('[name="location"]', "B2 quarantine"),
            ('[name="evidence"]', "Eight sound, two damaged"),
        ))
        case_id = state["discrepancies"][0]["id"]
        assert state["custody"][0]["remainingValue"] == 20
        actor("staff")
        browser.button("Transfer details", "tbody tr", "In transit")
        browser.expect(browser.has("B2 quarantine", browser_tools.DIALOG), "Discrepancy evidence in browser")
        browser.button("Propose resolution", browser_tools.DIALOG)
        browser.field('[name="disposition"]', "RETURN")
        browser.field('[name="evidence"]', "Verified return to source")
        browser.button("Propose resolution", browser_tools.DIALOG)
        browser.saved()
        fresh("CONFIRM_SOURCE", "source", caseId=case_id, evidence="Source confirms the return")
        fresh("CONFIRM_DESTINATION", "destination", caseId=case_id, evidence="Destination confirms the return")
        actor("source")
        browser.button("Transfer details", "tbody tr", "In transit")
        browser.button("Post disposition", browser_tools.DIALOG)
        browser.field('[name="evidence"]', "Verified source handover and sellable inspection")
        browser.button("Post disposition", browser_tools.DIALOG)
        browser.saved()
        returned = http.api("GET", endpoint, token("source"))[1]
        assert returned["status"] == "RECEIVED" and returned["discrepancies"][0]["resolved"]
        assert returned["custody"][0]["remainingValue"] == 0
        fresh("CLOSE", "source", evidence="Discrepancy reconciliation signed")

        self_request = http.api("POST", API, token("source"),
                                data | {"items": [{"productId": product, "quantity": 1}]}, (201,))[1]["id"]
        for action_name, status in (("RESERVE", 200), ("RELEASE", 409), ("CANCEL", 200)):
            http.api("POST", API + "/" + self_request + "/commands/" + action_name, token("source"), {
                "commandId": str(uuid4()), "revision": 1, "evidence": "Isolated combined-role fixture",
            }, (status,))
        sql(container, f"""BEGIN;
            UPDATE warehouses SET operational_active=false WHERE id='{destination}';
            UPDATE warehouse_assignments SET ends_at=clock_timestamp(),ended_by=user_id,end_reason='B2 isolated revocation'
                WHERE warehouse_id='{destination}' AND ends_at IS NULL;
            COMMIT;""")
        endpoint = API + "/" + transfer["id"]
        posting("RECEIVE", "destination", original, (404,))
        print("PASS isolated authenticated browser: reserve, release, dispatch, receipt 38 + 2, custody display and closure")
        print("PASS isolated browser discrepancy: damaged custody, proposal and verified return to source")
        print("PASS scoped API: peer and revoked-JWT replay denied, same-key replay, changed evidence conflict, combined-role self-approval denial and exact audit/value reconciliation")
    finally:
        browser.js("sessionStorage.removeItem('distribumind_session')")
        browser.socket.close()


def main():
    verify_ports()
    signature = uuid4().hex[:10]
    artifact = ROOT / "artifacts" / "phase30b-b2" / ("smoke-" + signature)
    artifact.mkdir(parents=True)
    jar = ROOT / "Backend/target/distribumind-backend-0.1.0.jar"
    migration = "V35__transfer_custody_and_resolution.sql"
    with ZipFile(jar) as packaged:
        assert packaged.read("BOOT-INF/classes/db/migration/" + migration) == (
            ROOT / "Backend/src/main/resources/db/migration" / migration).read_bytes()
    processes = []
    container_id = None
    native_bin = os.environ.get("B2_NATIVE_PG_BIN")
    native_bin = Path(native_bin).resolve(strict=True) if native_bin else None
    native_client = os.environ.get("B2_NATIVE_PG_CLIENT_BIN")
    native_client = Path(native_client).resolve(strict=True) if native_client and native_bin else native_bin
    native_data = None
    native_process = None
    env = os.environ | {"VITE_API_BASE_URL": http.ORIGIN}
    password = secrets.token_hex(24)

    def start(name, args, cwd, settings):
        with (artifact / (name + ".log")).open("wb") as log:
            process = subprocess.Popen(args, cwd=cwd, env=settings, creationflags=WINDOW, stdout=log, stderr=subprocess.STDOUT)
        processes.append(process)
        return process

    try:
        if native_bin:
            native_data, native_process = native_cluster(native_bin, native_client, artifact)
        else:
            container_id = docker_cluster(signature, env, password)
            end = monotonic() + 30
            while monotonic() < end:
                try:
                    if sql(container_id, "SELECT current_database()") == DB:
                        break
                except RuntimeError:
                    sleep(0.5)
            else:
                raise RuntimeError("Disposable database readiness failed")
        settings = env | {
            "DB_URL": f"jdbc:postgresql://127.0.0.1:{DB_PORT}/{DB}",
            "DB_USERNAME": ROLE, "DB_PASSWORD": password, "SERVER_PORT": "18862",
            "CORS_ALLOWED_ORIGINS": browser_tools.UI, "JWT_SECRET": secrets.token_hex(48), "AI_SERVICE_TOKEN": "",
        }
        backend = start("backend", [JAVA, "-jar", str(jar), "--server.address=127.0.0.1"], ROOT, settings)
        wait_http(http.ORIGIN + "/actuator/health", backend, "Backend")
        vite = ROOT / "Frontend/node_modules/vite/bin/vite.js"
        build = start("frontend-build", [NODE, str(vite), "build", "--outDir", str(artifact / "ui")],
                      ROOT / "Frontend", env)
        if build.wait(timeout=75) != 0:
            raise RuntimeError("Isolated frontend build failed")
        ui = start("frontend", [NODE, str(vite), "preview", "--outDir", str(artifact / "ui"),
                               "--host", "127.0.0.1", "--port", "15862", "--strictPort"], ROOT / "Frontend", env)
        wait_http(browser_tools.UI + "/login", ui, "Frontend")
        chrome = start("chrome", [str(CHROME_EXE), "--headless=new", "--disable-gpu", "--no-first-run",
                                  "--remote-debugging-port=19862", "--user-data-dir=" + str(artifact / "chrome"),
                                  "about:blank"], ROOT, env)
        wait_http(CHROME + "/json/list", chrome, "Chrome")
        smoke(native_client or container_id, artifact, signature)
        print("Evidence:", artifact)
    finally:
        for process in reversed(processes):
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait(timeout=10)
        if container_id:
            subprocess.run([DOCKER, "stop", "--timeout", "15", container_id], timeout=25,
                           capture_output=True, check=True)
        if native_data:
            native_command(native_bin, "pg_ctl", "stop", "-D", str(native_data), "-m", "fast", "-w", "-t", "20")
            native_process.wait(timeout=10)


if __name__ == "__main__":
    main()
