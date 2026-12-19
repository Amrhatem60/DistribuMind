"""Disposable populated upgrade and authenticated order-to-cash browser acceptance."""

from base64 import b64decode
from hashlib import sha256
import json
import os
from pathlib import Path
import secrets
import socket
import subprocess
import sys
from uuid import uuid4
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(ROOT / "verification/phase30b"))
import transfer_smoke as support

PG_PORT, API_PORT, UI_PORT, CHROME_PORT = 55478, 18869, 15869, 19869
support.DB = support.ROLE = "phase30c_acceptance"
support.DB_PORT = PG_PORT
support.http.ORIGIN = f"http://127.0.0.1:{API_PORT}"
support.browser_tools.UI = f"http://127.0.0.1:{UI_PORT}"
support.CHROME = f"http://127.0.0.1:{CHROME_PORT}"
ARTIFACTS = ROOT / "artifacts/phase30c"
PORTABLE = ROOT / "artifacts/phase30b-b2/portable-pg16"
NATIVE, CLIENT = PORTABLE / "zonky-runtime/bin", PORTABLE / "unpacked/pgsql/bin"
ARCHIVE = ROOT / "artifacts/phase30b-activation-rehearsal/run-20261212T151357Z-740baf/operational-v33.dump"
V36 = ROOT / "artifacts/phase30b-b4/verified-candidate-v36.jar"
DIALOG = support.browser_tools.DIALOG


def sql(statement):
    return support.sql(CLIENT, statement)


def fingerprint(columns):
    quote = lambda name: '"' + name.replace('"', '""') + '"'
    lines = ["BEGIN ISOLATION LEVEL REPEATABLE READ READ ONLY;"]
    for table, names in sorted(columns.items()):
        selected = ",".join(map(quote, names))
        lines.append(f"""SELECT jsonb_build_array(count(*),
            encode(sha256(convert_to(COALESCE(string_agg(to_jsonb(t)::text,chr(10)
                ORDER BY to_jsonb(t)::text COLLATE "C"),''),'UTF8')),'hex'))
            FROM (SELECT {selected} FROM public.{quote(table)}) t;""")
    lines.append("ROLLBACK;")
    return dict(zip(sorted(columns), map(json.loads, sql(chr(10).join(lines)).splitlines()), strict=True))


def guard_version(version):
    actual = sql("""SELECT current_database(),current_user,inet_server_port(),max(version::integer),
        count(*) FILTER(WHERE success),current_setting('server_version_num') FROM flyway_schema_history;""")
    assert actual == f"{support.DB}|{support.ROLE}|{PG_PORT}|{version}|{version}|160016", actual


def main(browser_only=False):
    for port in (PG_PORT, API_PORT, UI_PORT, CHROME_PORT):
        with socket.socket() as listener:
            listener.bind(("127.0.0.1", port))
    manifest = json.loads(ARCHIVE.with_name("backup-evidence.json").read_text(encoding="utf-8"))
    assert sha256(ARCHIVE.read_bytes()).hexdigest() == manifest["sha256"]
    assert sha256(V36.read_bytes()).hexdigest() == "0baf26b8c38bb7ff17b5aa42ff99ce720e3766aca3d3a9bbac1bd419cf21c82f"
    candidate = Path((ARTIFACTS / "candidate-package.txt").read_text(encoding="utf-8").strip()).resolve(strict=True)
    assert candidate.is_relative_to(ARTIFACTS.resolve())
    migrations = ROOT / "Backend/src/main/resources/db/migration"
    with ZipFile(candidate) as release:
        assert release.testzip() is None
        entries = [entry for entry in release.namelist()
                   if entry.startswith("BOOT-INF/classes/db/migration/V") and entry.endswith(".sql")]
        assert sorted(int(Path(entry).name.split("__")[0][1:]) for entry in entries) == list(range(1, 40))
        for entry in entries:
            assert release.read(entry) == (migrations / Path(entry).name).read_bytes(), entry
    run = ARTIFACTS / f"acceptance-{uuid4().hex[:10]}"
    run.mkdir()
    print("Evidence:", run, flush=True)
    data, postgres = support.native_cluster(NATIVE, CLIENT, run)
    processes = []
    env = {key: val for key, val in os.environ.items() if not key.startswith(("DB_", "PG", "SPRING_", "FLYWAY_", "AI_SERVICE_"))}
    env |= {"DB_URL": f"jdbc:postgresql://127.0.0.1:{PG_PORT}/{support.DB}", "DB_USERNAME": support.ROLE,
            "DB_PASSWORD": secrets.token_hex(24), "JWT_SECRET": secrets.token_hex(48), "SERVER_PORT": str(API_PORT),
            "CORS_ALLOWED_ORIGINS": support.browser_tools.UI, "AI_SERVICE_BASE_URL": "http://127.0.0.1:1",
            "AI_SERVICE_TOKEN": ""}

    def start(name, arguments):
        with (run / f"{name}.log").open("wb") as log:
            launched = subprocess.Popen(arguments, cwd=ROOT, env=env, creationflags=support.WINDOW,
                                        stdout=log, stderr=subprocess.STDOUT)
        processes.append(launched)
        return launched

    def boot(name, package):
        service = start(name, [support.JAVA, "-jar", str(package), "--server.address=127.0.0.1"])
        support.wait_http(support.http.ORIGIN + "/actuator/health", service, name)
        return service

    try:
        if browser_only:
            boot("fresh-v39", candidate)
            guard_version(39)
            print("PASS fresh packaged V39 browser database", flush=True)
        else:
            before = verify_upgrade(run, boot, candidate)
        vite = ROOT / "Frontend/node_modules/vite/bin/vite.js"
        frontend = start("frontend", [support.NODE, str(vite), "preview", "--outDir", str(ARTIFACTS / "frontend-dist"),
                                      "--host", "127.0.0.1", "--port", str(UI_PORT), "--strictPort"])
        support.wait_http(support.browser_tools.UI + "/login", frontend, "Frontend")
        chrome = start("chrome", [str(support.CHROME_EXE), "--headless=new", "--disable-gpu", "--no-first-run",
                                  f"--remote-debugging-port={CHROME_PORT}", f"--user-data-dir={run / 'chrome'}", "about:blank"])
        support.wait_http(support.CHROME + "/json/list", chrome, "Chrome")
        result = browser_workflow(run)
        result["migration_to"] = 39
        if not browser_only:
            result.update({"migration_from": 36, "unchanged_original_tables": len(before)})
        (run / "result.json").write_text(json.dumps(result, indent=2), encoding="utf-8")
    finally:
        for process in reversed(processes):
            if process.poll() is None:
                process.terminate()
                try:
                    process.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    process.kill()
                    process.wait(timeout=10)
        support.native_command(NATIVE, "pg_ctl", "stop", "-D", str(data), "-m", "fast", "-w", "-t", "20")
        postgres.wait(timeout=10)


def verify_upgrade(run, boot, candidate):
    support.native_command(CLIENT, "pg_restore", "--exit-on-error", "--single-transaction", "--no-owner",
                           "--no-privileges", "-h", "127.0.0.1", "-p", str(PG_PORT),
                           "-U", support.ROLE, "-d", support.DB, str(ARCHIVE))
    guard_version(33)
    old = boot("populated-v36", V36)
    guard_version(36)
    columns = json.loads(sql("""
        SELECT jsonb_object_agg(table_name,cols) FROM (
            SELECT c.table_name,array_agg(c.column_name ORDER BY c.ordinal_position) AS cols
            FROM information_schema.columns c JOIN information_schema.tables t USING(table_schema,table_name)
            WHERE c.table_schema='public' AND t.table_type='BASE TABLE' AND c.table_name<>'flyway_schema_history'
            GROUP BY c.table_name) tables;"""))
    before = fingerprint(columns)
    old.terminate()
    old.wait(timeout=15)
    boot("populated-v39", candidate)
    guard_version(39)
    after = fingerprint(columns)
    assert before == after, [table for table in before if before[table] != after[table]]
    (run / "upgrade.json").write_text(json.dumps({"before": before, "after": after}, indent=2), encoding="utf-8")
    print("PASS populated V36 to V39 fingerprints:", len(before), flush=True)
    return before


def fixtures(query=sql, login=None):
    query("CREATE EXTENSION IF NOT EXISTS pgcrypto")
    password = secrets.token_urlsafe(24)
    actors = {}
    for name, roles in {
        "warehouse": ("MANAGER", "WAREHOUSE", "DELIVERY_COORDINATOR"),
        "finance": ("FINANCE",), "driver": ("DELIVERY",), "peer": ("WAREHOUSE",),
    }.items():
        actor, email = str(uuid4()), f"{name}@phase30c.test"
        grants = ",".join(f"'{role}'" for role in roles)
        query(f"""INSERT INTO users(id,full_name,email,password_hash)
            VALUES ('{actor}','C3 test {name}','{email}',crypt('{password}',gen_salt('bf')));
            INSERT INTO user_roles SELECT '{actor}',id FROM roles WHERE name IN ({grants});""")
        session = login(email) if login else support.http.api("POST", "/auth/login", body={"email": email, "password": password})[1]
        actors[name] = (actor, session)
    site, category, unit, product, customer, prices, vehicle = [str(uuid4()) for _ in range(7)]
    primary, _ = actors["warehouse"]
    query(f"""BEGIN;
        INSERT INTO warehouses(id,code,name,address,created_at,updated_at)
            VALUES ('{site}','C3-TEST','C3 test site','Test address',now(),now());
        INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
            VALUES ('{site}','{primary}','PRIMARY_MANAGER','{primary}','C3 disposable fixture');
        UPDATE warehouses SET operational_active=true WHERE id='{site}';
        INSERT INTO categories(id,name) VALUES ('{category}','C3 category');
        INSERT INTO units(id,code,name) VALUES ('{unit}','C3EA','Each');
        INSERT INTO products(id,sku,name,unit_id,category_id,weight,volume,dispatch_dimensions_verified)
            VALUES ('{product}','C3-SKU','C3 test item','{unit}','{category}',1,0.01,true);
        INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,avg_cost,avg_cost_known,valuation_state,known_value)
            VALUES (gen_random_uuid(),'{product}','{site}',100,now(),12,true,'KNOWN',1200);
        INSERT INTO customers(id,code,name,credit_limit,address,sales_rep_id)
            VALUES ('{customer}','C3-CUSTOMER','C3 test customer',100000,'Proof address','{primary}');
        INSERT INTO price_lists(id,name,customer_id) VALUES ('{prices}','C3 exact price','{customer}');
        INSERT INTO price_list_items(price_list_id,product_id,unit_price) VALUES ('{prices}','{product}',20);
        INSERT INTO vehicles(id,registration_number,capacity,capacity_unit,volume_capacity_m3)
            VALUES ('{vehicle}','C3-VEHICLE',50,'kg',0.50);
        COMMIT;""")
    return actors, site, product, customer, vehicle


def browser_workflow(run, seed=fixtures, query=sql, draft_check=None, checkpoint=None, starting_quantity=100):
    actors, site, product, customer, vehicle = seed()

    def api(actor, method, path, body=None, expected=(200,)):
        return support.http.api(method, "/api/v1" + path, actors[actor][1]["accessToken"], body, expected)[1]

    today = query("SELECT CURRENT_DATE")
    order = api("warehouse", "POST", "/sales-orders", {
        "customerId": customer, "warehouseId": site, "orderDate": today, "paymentType": "CREDIT",
        "items": [{"productId": product, "quantity": 80}],
    }, (201,))
    order_id, number = order["order"]["id"], order["order"]["orderNumber"]
    order_path = f"/sales-orders/{order_id}"
    api("peer", "GET", order_path, expected=(404,))
    api("warehouse", "POST", order_path + "/confirm", {"expectedVersion": 0, "commandId": str(uuid4())})
    if checkpoint:
        checkpoint("confirmed", api, order_id, None, None, None)
    browser = support.Browser()

    def navigate(actor, route):
        browser.actor(actors[actor][1], route)

    def cell(label, reference):
        browser.button(label, "tbody tr", reference)

    def submit(label):
        browser.button(label, DIALOG)
        browser.saved()

    try:
        browser.go("/login")
        navigate("warehouse", "/fulfilment")
        cell("Record pick", number)
        browser.field(f'[name="issue-{order["items"][0]["id"]}"]', "50")
        browser.field('[name="shortageReason"]', "Customer agreed separate shipments")
        submit("Record pick")
        cell("Shipments", number)
        submit("Confirm packed")
        shipment = api("warehouse", "GET", order_path + "/shipments")[0]["id"]
        if checkpoint:
            checkpoint("packed", api, order_id, shipment, None, browser)
        navigate("warehouse", "/deliveries")
        browser.button("New delivery plan")
        browser.field('[name="plannedDate"]', today)
        browser.field('[name="vehicleId"]', vehicle)
        browser.field('[name="driverId"]', actors["driver"][0])
        browser.field('select:not([name])', shipment)
        submit("Save plan")
        plan = next(row for row in api("warehouse", "GET", "/delivery-plans")
                    if any(stop["shipmentId"] == shipment for stop in row["stops"]))
        cell("Assign", plan["number"])
        submit("Assign plan")
        cell("Dispatch", plan["number"])
        submit("Dispatch plan")
        api("finance", "POST", "/invoices", {"salesOrderId": order_id, "fulfilmentIds": [shipment]}, (409,))
        if checkpoint:
            checkpoint("dispatched", api, order_id, shipment, plan["id"], browser)
        print("PASS browser picked, packed, and dispatched with early invoice denied", flush=True)
        navigate("driver", "/deliveries")
        cell("View", plan["number"])
        browser.button("Update stop", DIALOG)
        browser.field('[name="result"]', "DELIVERED")
        browser.field('[name="proofReference"]', "C3-POD-50")
        submit("Update stop")
        if checkpoint:
            checkpoint("delivered", api, order_id, shipment, plan["id"], browser)
        navigate("finance", "/invoices")
        browser.button("New invoice")
        browser.field("select", order_id)
        selector = json.dumps(f'input[value="{shipment}"]')
        browser.expect(f"Boolean(document.querySelector({selector}))", "Delivered shipment eligible")
        browser.js(f"document.querySelector({selector}).click()")
        submit("Save draft")
        invoice_id = query(f"SELECT id FROM invoices WHERE sales_order_id='{order_id}'")
        if draft_check:
            draft_check(invoice_id, actors["finance"][1]["accessToken"])
        invoice = api("finance", "GET", f"/invoices/{invoice_id}")
        cell("Issue", invoice["invoice"]["number"])
        submit("Issue invoice")
        navigate("finance", "/payments")
        browser.button("Record payment")
        browser.field("select:not([name])", customer)
        browser.field('[name="amount"]', "1200")
        browser.field(f'[name="allocation-{invoice_id}"]', "1000")
        submit("Record payment")
        if checkpoint:
            checkpoint("paid", api, order_id, shipment, invoice_id, browser)
        navigate("warehouse", "/returns")
        browser.button("New return")
        browser.field("select", invoice_id)
        line = invoice["items"][0]["fulfilmentItemId"]
        browser.field(f'[name="quantity-{line}"]', "3")
        browser.field('[name="reason"]', "Accepted unopened return")
        submit("Save request")
        returned = api("warehouse", "GET", "/returns")[0]
        cell("Inspect", returned["number"])
        return_line = returned["items"][0]["id"]
        browser.field(f'[name="disposition-{return_line}"]', "RESTOCKABLE")
        browser.field(f'[name="warehouse-{return_line}"]', site)
        submit("Inspect return")
        cell("Receive", returned["number"])
        submit("Receive return")
        navigate("finance", "/returns")
        cell("Approve credit", returned["number"])
        submit("Approve return")
        browser.expect(browser.has("CREDITED"), "Finance credit posted")
        screenshot = browser.call("Page.captureScreenshot", format="png")["data"]
        (run / "order-to-cash-return.png").write_bytes(b64decode(screenshot))
    finally:
        browser.socket.close()
    balances = query(f"""
        SELECT quantity,reserved_qty,quantity-reserved_qty,known_value FROM stock_balances
        WHERE warehouse_id='{site}' AND product_id='{product}';
        SELECT amount FROM credit_notes WHERE invoice_id='{invoice_id}';
        SELECT amount-(SELECT SUM(allocated_amount) FROM sales_ar_payment_totals WHERE invoice_id='{invoice_id}')
            FROM payments WHERE customer_id='{customer}';""")
    physical = starting_quantity - 47
    assert balances.splitlines() == [
        f"{physical}.000|30.000|{physical-30}.000|{physical*12}.000000", "60.00", "200.00"
    ], balances
    print("PASS assigned proof, invoice, payment, receipt and independent return credit", flush=True)
    return {"browser": "PASS", "unauthorized_peer": 404, "predelivery_invoice": 409,
            "physical": physical, "reserved": 30, "available": physical-30, "carrying_value": physical*12,
            "credit": 60, "unapplied": 200}


if __name__ == "__main__":
    import argparse

    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--browser-only", action="store_true", help="Use a fresh V39 database and reuse the retained populated upgrade evidence")
    main(parser.parse_args().browser_only)
