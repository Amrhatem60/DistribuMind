"""Verify or preview Phase E using the shared isolated priority launcher."""

import json
from pathlib import Path
import os
import shutil
import sys
from xml.etree import ElementTree
from uuid import uuid4

import or_workspace as priority

SUPER = "phase-e-super@example.test"
ADMIN = "phase-e-admin@example.test"
KEEPER = "or-warehouse@example.test"
BUYER = "phase-e-buyer@example.test"
BROWSER_PHONE = "+201012345680"
ACTIVATION_PHONE = "+201012345679"
BASE = "/api/v1"


def add_fixtures(sql, password, product):
    admin, buyer, browser_actor, other, supplier, open_order, draft, inactive, empty = (str(uuid4()) for _ in range(9))
    site = sql("SELECT id FROM warehouses WHERE code='OR-DEMO';")
    sql(f"""BEGIN;
        INSERT INTO users(id,full_name,email,password_hash) VALUES
            ('{admin}','Demo Administrator','{ADMIN}',crypt('{password}',gen_salt('bf'))),
            ('{buyer}','Demo Buyer','{BUYER}',crypt('{password}',gen_salt('bf'))),
            ('{browser_actor}','Demo Browser Manager','phase-e-browser@example.test',crypt('{password}',gen_salt('bf')));
        UPDATE users SET phone='{BROWSER_PHONE}' WHERE id='{browser_actor}';
        INSERT INTO user_roles SELECT '{admin}',id FROM roles WHERE name='ADMIN';
        INSERT INTO user_roles SELECT '{buyer}',id FROM roles WHERE name IN ('MANAGER','PURCHASING');
        INSERT INTO user_roles SELECT '{browser_actor}',id FROM roles WHERE name='MANAGER';
        INSERT INTO warehouses(id,code,name,address,created_at,updated_at)
            VALUES ('{other}','E-OTHER','Other demo warehouse','Synthetic address',now(),now());
        INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,avg_cost,avg_cost_known,valuation_state,known_value)
          VALUES (gen_random_uuid(),'{product}','{other}',21,now(),12,true,'KNOWN',252);
        INSERT INTO inventory_reorder_levels(id,product_id,warehouse_id,reorder_level,target_quantity)
            VALUES (gen_random_uuid(),'{product}','{site}',125,160);
        UPDATE products SET description = 'Synthetic description for the Phase E preview.' WHERE id = '{product}';
        INSERT INTO products(id,sku,name,unit_id,category_id,status)
            SELECT '{inactive}','E-INACTIVE','Inactive demo item',unit_id,category_id,'INACTIVE'
            FROM products WHERE id = '{product}';
        INSERT INTO products(id,sku,name,unit_id,category_id,status)
            SELECT '{empty}','E-EMPTY','Empty demo item',unit_id,category_id,'ACTIVE' FROM products WHERE id = '{product}';
        INSERT INTO stock_balances(id,product_id,warehouse_id,quantity,updated_at,valuation_state,known_value)
            VALUES (gen_random_uuid(),'{empty}','{site}',0,now(),'EMPTY',0);
        INSERT INTO customers(code,name,is_active) VALUES
            ('E-CLIENT','Active demo customer',true),('E-CLIENT-OFF','Inactive demo customer',false);
        INSERT INTO suppliers(id,name) VALUES ('{supplier}','Phase E demonstration supplier');
        INSERT INTO purchase_orders(id,po_number,supplier_id,order_date,status,subtotal,prepared_by)
            VALUES ('{open_order}','E-OPEN','{supplier}',current_date,'SUBMITTED',80,'{buyer}'),
                   ('{draft}','E-DRAFT','{supplier}',current_date,'DRAFT',80,'{buyer}');
        INSERT INTO purchase_order_items(purchase_order_id,product_id,quantity,unit_cost,line_total)
            VALUES ('{open_order}','{product}',10,8,80),('{draft}','{product}',10,8,80);
        INSERT INTO notifications(user_id,type,message)
            SELECT id,'LEGACY_DEMO','Notice preserved from V39' FROM users WHERE email='{ADMIN}';
        COMMIT;""")
    return dict(site=site, other=other, product=product, supplier=supplier, open_order=open_order, buyer=buyer)


def original_columns(sql):
    return json.loads(sql("""
        SELECT jsonb_object_agg(table_name, columns) FROM (
            SELECT c.table_name,array_agg(c.column_name ORDER BY c.ordinal_position) columns
            FROM information_schema.columns c JOIN information_schema.tables t USING(table_schema,table_name)
            WHERE c.table_schema='public' AND t.table_type='BASE TABLE' GROUP BY c.table_name
        ) t;
        """))


def fingerprint(sql, columns, exclude_new_roles=False):
    def quote(name):
        return '"' + name.replace('"', '""') + '"'
    queries = []
    for table, names in sorted(columns.items()):
        columns_sql = ",".join(map(quote, names))
        source = f"SELECT {columns_sql} FROM public.{quote(table)}"
        if table == "flyway_schema_history":
            source += " WHERE version::integer <= 39"
        if exclude_new_roles and table == "roles":
            source += " WHERE name <> 'SUPER_ADMIN'"
        queries.append(f"""
            SELECT jsonb_build_array(count(*),encode(sha256(convert_to(
              COALESCE(string_agg(to_jsonb(t)::text,chr(10) ORDER BY to_jsonb(t)::text COLLATE "C"),''),'UTF8')),'hex'))
            FROM ({source}) t;
            """)
    return dict(zip(sorted(columns), map(json.loads, sql("\n".join(queries)).splitlines()), strict=True))


def prepare_upgrade(sql, start_backend, password, support):
    base = priority.ARTIFACTS / "run-4a585cd259/target/distribumind-backend-0.1.0.jar"
    priority.verify_package(base)
    backend = start_backend("baseline-v39", base)
    assert sql("SELECT max(version::int) FROM flyway_schema_history WHERE success") == "39"
    product = priority.fixtures(sql, password)
    fixtures = add_fixtures(sql, password, product)
    original = original_columns(sql)
    baseline = fingerprint(sql, original)
    backend.terminate()
    backend.wait(timeout=15)
    return product, (original, baseline), fixtures


def verify_original(sql, original):
    columns, baseline = original
    after = fingerprint(sql, columns, exclude_new_roles=True)
    assert after == baseline, [name for name in baseline if after[name] != baseline[name]]
    print(f"PASS populated V39 upgrade preserved the original columns and checksums of {len(columns)} tables", flush=True)


def check_legacy_login(sql, support, password, populated):
    api = support.http.api
    assert api("GET", "/auth/otp/mode")[1] is False
    api("POST", "/auth/otp/request", body={"identifier": priority.MANAGER, "purpose": "LOGIN"}, expected=(404,))
    if populated:
        session = api("POST", "/auth/login", body={"email": priority.MANAGER, "password": password})[1]
        assert api("GET", "/auth/me", session["accessToken"])[1]["id"] == sql(
            f"SELECT id FROM users WHERE email='{priority.MANAGER}';")
        following = api("POST", "/auth/refresh", body={"refreshToken":session["refreshToken"]})[1]
        api("POST", "/auth/logout", body={"refreshToken":session["refreshToken"]}, expected=(204,))
        api("GET", "/auth/me", following["accessToken"], expected=(401,))


def otp_request(api, identifier, purpose="LOGIN", expected=(200,)):
    return api("POST", "/auth/otp/request", body={"identifier": identifier, "purpose": purpose}, expected=expected)[1]


def code_body(challenge):
    return {"challengeId": challenge["challengeId"], "code": challenge["mockCode"]}


def login(api, identifier):
    return api("POST", "/auth/otp/login", body=code_body(otp_request(api, identifier)))[1]


def auth_checks(api, sql):
    assert api("GET", "/auth/otp/mode")[1] is True
    api("POST", "/auth/login", body={"email": ADMIN, "password": "unused-password"}, expected=(404,))
    admin = login(api, ADMIN)
    super_admin = login(api, SUPER)
    other = otp_request(api, "absent@example.test")
    assert set(other) == {"challengeId", "mockCode", "expiresIn", "resendAfter"}
    otp_request(api, "absent@example.test", expected=(429,))
    for _ in range(5):
        wrong = "0000" if other["mockCode"] != "0000" else "1111"
        api("POST", "/auth/otp/login", body={**code_body(other), "code": wrong}, expected=(401,))
    api("POST", "/auth/otp/login", body=code_body(other), expected=(401,))

    access, privileged = admin["accessToken"], super_admin["accessToken"]
    root_id = super_admin["user"]["id"]
    api("POST", BASE + "/users", access,
        {"fullName":"Forbidden grant", "email":"someone@example.test", "roles":["SUPER_ADMIN"]}, (403,))
    api("PATCH", BASE + f"/users/{root_id}/status", access, {"active":False}, (403,))
    api("PATCH", BASE + f"/users/{root_id}/status", privileged, {"active":False}, (403,))
    api("GET", BASE + "/audit-events", privileged, expected=(200,))

    challenge = otp_request(api, ACTIVATION_PHONE, "REGISTER")
    verify = api("POST", "/auth/otp/verify-registration", body=code_body(challenge))[1]
    api("POST", "/auth/otp/verify-registration", body=code_body(challenge), expected=(401,))
    profile = {**verify, "fullName": "Demo registration", "roles":["SUPER_ADMIN"]}
    api("POST", "/auth/otp/register", body=profile, expected=(202,))
    api("POST", "/auth/otp/register", body=profile, expected=(401,))
    pending = sql(f"SELECT id FROM users WHERE phone='{ACTIVATION_PHONE}';")
    response = api("GET", BASE + "/users/" + pending, access)[1]
    assert response["activationPending"] and not response["active"] and response["roles"] == []
    api("PATCH", BASE + f"/users/{pending}/status", access, {"active":True}, (409,))
    api("POST", "/auth/otp/login", body=code_body(otp_request(api, ACTIVATION_PHONE)), expected=(401,))
    # The approved administrator chooses the operational role and then activates the account.
    api("PATCH", BASE + "/users/" + pending, access,
        {"fullName":response["fullName"], "email":response["email"], "roles":["WAREHOUSE"]})
    api("PATCH", BASE + f"/users/{pending}/status", access, {"active":True})
    assert sql(f"SELECT is_active AND NOT activation_pending FROM users WHERE id='{pending}';") == "t"

    refreshed = api("POST", "/auth/refresh", body={"refreshToken": admin["refreshToken"]})[1]
    api("GET", "/auth/me", access, expected=(401,))
    api("POST", "/auth/refresh", body={"refreshToken": admin["refreshToken"]}, expected=(409,))
    return refreshed, super_admin


def delivery_and_regression(api, sql, fixture, admin, super_admin):
    manager = login(api, priority.MANAGER)
    keeper = login(api, KEEPER)
    buyer = login(api, BUYER)
    auth = admin["accessToken"]
    wh = keeper["accessToken"]
    mgr = manager["accessToken"]
    stocks = api("GET", BASE + "/inventory/stock-health", wh)[1]
    assert len(stocks) == 2 and all(row["warehouseId"] == fixture["site"] for row in stocks)
    assert any(row["availableQuantity"] == 120 and row["status"] == "LOW_STOCK" for row in stocks)
    assert any(row["availableQuantity"] == 0 and row["status"] == "OUT_OF_STOCK" for row in stocks)
    assert api("GET", BASE + "/inventory/stock-health?warehouseId=" + fixture["other"], wh)[1] == []
    assert len(api("GET", BASE + "/inventory/stock-health", mgr)[1]) == 3
    assert all(row["status"] == "ACTIVE" for row in api("GET", BASE + "/products?activeOnly=true", mgr)[1]["content"])
    assert [row["code"] for row in api("GET", BASE + "/customers?activeOnly=true", mgr)[1]["content"]] == ["E-CLIENT"]
    assert [row["poNumber"] for row in api("GET", BASE + "/purchase-orders?openOnly=true", mgr)[1]["content"]] == ["E-OPEN"]
    api("POST", BASE + "/purchase-orders/" + fixture["open_order"] + "/approve", super_admin["accessToken"], expected=(403,))
    independent = api("POST", BASE + "/purchase-orders/" + fixture["open_order"] + "/approve",
                      buyer["accessToken"], expected=(409,))[1]
    assert "different manager" in independent["error"]
    api("GET", BASE + "/invoices", super_admin["accessToken"])
    api("POST", BASE + f"/invoices/{uuid4()}/void", super_admin["accessToken"],
        {"reason": "Synthetic authorization check"}, (403,))

    draft = {"title":"Phase E test announcement","message":"Warehouse training","priority":"HIGH",
             "audience":{"all":False,"users":[keeper["user"]["id"]],"roles":["WAREHOUSE"],"warehouses":[fixture["site"]]}}
    api("POST", BASE + "/notification-management/preview", mgr, draft, (403,))
    for selection, size in (
        ({"users": [keeper["user"]["id"]]}, 1),
        ({"roles": ["WAREHOUSE"]}, 2),
        ({"warehouses": [fixture["site"]]}, 1),
    ):
        only = api("POST", BASE + "/notification-management/preview", auth, {**draft, "audience": selection})[1]
        assert len(only["recipients"]) == size
    preview = api("POST", BASE + "/notification-management/preview", auth, draft)[1]
    assert len(preview["recipients"]) == 2
    confirmation = {"requestId":str(uuid4()),"fingerprint":preview["fingerprint"],"draft":draft}
    stale = {**confirmation,"draft":{**draft,"message":"Changed"}}
    api("POST", BASE + "/notification-management/send", auth, stale, (409,))
    assert api("POST", BASE + "/notification-management/send", auth, confirmation)[1] == 2
    api("POST", BASE + "/notification-management/send", auth, confirmation, (409,))
    recipients = api("GET", BASE + f"/notification-management/{confirmation['requestId']}/recipients", auth)[1]
    assert len(recipients) == 2 and len({row["id"] for row in recipients}) == 2
    notification = next(row for row in api("GET", BASE + "/notifications", wh)[1]["content"]
                        if row["title"] == draft["title"])
    api("PATCH", BASE + f"/notifications/{notification['id']}/read", mgr, expected=(404,))
    assert api("PATCH", BASE + f"/notifications/{notification['id']}/read", wh)[1]["read"]
    api("PATCH", BASE + "/notifications/read-all", wh)
    assert api("GET", BASE + "/notifications/unread-count", wh)[1] == 0
    assert sql(f"SELECT count(*) FROM notifications WHERE user_id='{keeper['user']['id']}' AND type='LOW_STOCK';") == "1"
    assert sql(f"SELECT count(*) FROM notifications WHERE user_id='{keeper['user']['id']}' AND type='OUT_OF_STOCK';") == "1"

    plan = {"type":"TRANSPORTATION","quantityUnit":"units","objectiveUnit":"EGP",
            "allocation":{"integer":True,"sources":[{"name":"Cairo","capacity":200},{"name":"Giza","capacity":400}],
                          "demands":[{"name":"Hub","quantity":500}],
                          "routes":[{"name":"Cairo","source":"Cairo","demand":"Hub","unitCost":5},
                                    {"name":"Giza","source":"Giza","demand":"Hub","unitCost":7}]}}
    optimum = api("POST", priority.SOLVE, mgr, plan)[1]
    assert optimum["status"] == "OPTIMAL" and optimum["objective"] == 3100
    api("POST", BASE + f"/users/{buyer['user']['id']}/revoke-sessions", auth, expected=(204,))
    api("GET", "/auth/me", buyer["accessToken"], expected=(401,))
    api("POST", "/auth/refresh", body={"refreshToken":buyer["refreshToken"]}, expected=(409,))
    return manager, keeper


def authenticate(browser, identifier):
    browser.go("/login")
    browser.field('input[name="identifier"]', identifier, "form")
    browser.button("Get sign-in code", "form")
    browser.expect("Boolean(document.querySelector('.phase-e-mock-code strong'))", "Mock delivery")
    code = browser.js("document.querySelector('.phase-e-mock-code strong').textContent")
    browser.field('input[name="code"]', code, "form")
    browser.button("Verify code", "form")
    browser.expect("!location.pathname.includes('login')", "New session opened")


def browser_checks(browser, run, manager, admin, fixture):
    browser.call("Emulation.setDeviceMetricsOverride", width=390, height=844, deviceScaleFactor=1, mobile=True)
    browser.go("/login")
    browser.expect(browser.has("Development only · Mock OTP"), "Mock disclosure")
    browser.expect("innerWidth === 390 && document.documentElement.scrollWidth <= 390", "Mobile OTP layout")
    priority.shot(browser, run, "otp-mobile")
    browser.go("/register")
    browser.field('input[name="identifier"]', "phase-e-web-registration@example.test", "form")
    browser.button("Get verification code", "form")
    browser.expect("Boolean(document.querySelector('.phase-e-mock-code strong'))", "Registration mock delivery")
    code = browser.js("document.querySelector('.phase-e-mock-code strong').textContent")
    browser.field('input[name="code"]', code, "form")
    browser.button("Verify code", "form")
    browser.field('input[name="fullName"]', "Browser registration", "form")
    browser.button("Submit registration", "form")
    browser.expect(browser.has("Registration submitted"), "Registration awaits activation")
    # A different existing manager identity can be issued immediately after the API checks.
    authenticate(browser, BROWSER_PHONE)
    browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=1080, deviceScaleFactor=1, mobile=False)
    browser.actor(manager, "/")
    for title, path, expected in (
        ("Active products","/products?activeOnly=true","Sample item"),
        ("Active customers","/customers?activeOnly=true","Active demo customer"),
        ("Open purchase orders","/purchase-orders?openOnly=true","E-OPEN"),
        ("Low stock items","/inventory/stock-health?attentionOnly=true","OR-DEMO-SKU"),
    ):
        browser.go("/")
        browser.expect(browser.has(title, ".kpi-grid"), title)
        browser.js(f"document.querySelector('.kpi-grid a[href={json.dumps(path)}]').click()")
        browser.expect(browser.has(expected, ".page-content"), expected)
        assert browser.js("location.pathname + location.search") == path
    browser.go("/products/" + fixture["product"])
    browser.expect(browser.has("Synthetic description for the Phase E preview"), "Product description")
    browser.expect(browser.has("Physical sellable"), "Stock table")
    browser.go("/purchase-orders?openOnly=true")
    browser.button("View", "tbody")
    browser.expect(browser.has("Outstanding", "dialog"), "Purchase-order quantities")
    browser.expect(browser.has("Subtotal", "dialog"), "Purchase-order summary")
    priority.shot(browser, run, "purchase-order")
    browser.go("/operations-research")
    browser.button("Load demonstration")
    browser.button("Solve scenario")
    browser.expect(browser.has("3,100 EGP", ".or-output"), "OR still solves the demonstration")
    browser.actor(admin, "/users")
    browser.expect(browser.has("Browser registration", "tbody"), "New account visible to administrators")
    browser.expect(browser.has("Pending activation", "tbody"), "Pending activation visible")
    browser.actor(admin, "/notification-management")
    browser.field("label input:not([type=checkbox])", "Browser announcement", "form")
    browser.field("textarea", "Phase E browser verification", "form")
    browser.js("document.querySelector('.phase-e-check input').click()")
    browser.button("Preview recipients")
    browser.expect(browser.has("distinct active recipients"), "Recipient preview")
    browser.button("Confirm and send")
    browser.expect(browser.has("Notification delivered"), "Notification confirmation")
    browser.expect(browser.has("Browser announcement", "tbody"), "Delivery history")
    priority.shot(browser, run, "notification-management")
    browser.expect("document.querySelector('[aria-label^=Notifications]').ariaLabel !== 'Notifications (0 unread)'", "Bell unread count")
    browser.js("document.querySelector('[aria-label^=Notifications]').click()")
    browser.js("document.querySelector('.notifications-menu a').click()")
    browser.expect(browser.has("Browser announcement"), "Announcement in notification center")
    browser.call("Emulation.setDeviceMetricsOverride", width=390, height=844, deviceScaleFactor=1, mobile=True)
    browser.expect("innerWidth === 390 && document.documentElement.scrollWidth <= 390 && "
                   "document.querySelector('.sidebar').getBoundingClientRect().right <= 1", "Mobile notification center")
    priority.shot(browser, run, "notifications-mobile")
    browser.button("Mark all read", ".phase-e-notices")
    browser.expect("document.querySelector('[aria-label^=Notifications]').ariaLabel === 'Notifications (0 unread)'", "Bell cleared")


def smoke(run, env, sql, support, fixture, original):
    api = support.http.api
    admin, super_admin = auth_checks(api, sql)
    manager, _ = delivery_and_regression(api, sql, fixture, admin, super_admin)
    process = priority.launch(run, "chrome", [str(support.CHROME_EXE), "--headless=new", "--disable-gpu", "--no-first-run",
                              "--remote-debugging-address=127.0.0.1", f"--remote-debugging-port={priority.CHROME_PORT}",
                              f"--user-data-dir={run / 'chrome'}", "about:blank"], env)
    browser = None
    try:
        support.wait_http(support.CHROME + "/json/list", process, "Chrome")
        browser = support.Browser()
        browser_checks(browser, run, manager, admin, fixture)
    finally:
        if browser:
            browser.socket.close()
        process.terminate()
        process.wait(timeout=15)
    (run / "result.json").write_text(json.dumps({
        "versions": [*range(1, 40), 44, 45],
        "populatedUpgradePreservedTables": len(original[0]) if original else None,
        "verified": ["OTP lifecycle", "account activation", "authorization", "session revocation", "notification scopes",
                     "low stock deduplication", "dashboard filters", "product and procurement details", "OR regression",
                     "responsive OTP and notices"],
    }, indent=2), encoding="utf-8")
    print("PASS Phase E API/browser and ERP/OR regression", flush=True)


def regression(run, env, build, data, pg_bin, password):
    suites = ("Inventory", "SalesWorkflow", "CreditExposure", "Pricing", "Assistant")
    classes = [f"{suite}PostgresIntegrationTest" for suite in suites]
    classes.append("GoodsReceiptConcurrencyIntegrationTest")
    local = priority.ARTIFACTS / "dependencies/maven"
    maven = shutil.which("mvn.cmd") or shutil.which("mvn")
    settings = ["-o", f"-Dmaven.repo.local={local}"] if local.is_dir() else []
    process = priority.launch(run, "erp-regression", [os.environ.get("COMSPEC", "cmd.exe"), "/d", "/c",
                              maven, *settings, "-f", str(build / "pom.xml"),
                              "-Dtest=" + ",".join(classes), "test"],
                              {**env, "E_TEST_PGDATA": str(data), "E_TEST_DB_PASSWORD": password,
                               "E_TEST_DB_PORT": str(priority.DB_PORT),
                               "E_TEST_PG_CLIENT_BIN": str(pg_bin.resolve())})
    try:
        if process.wait(timeout=350):
            raise RuntimeError(f"ERP PostgreSQL regression failed. See {run / 'erp-regression.log'}")
    finally:
        if process.poll() is None:
            process.terminate()
            process.wait(timeout=10)
    reports = build / "target/surefire-reports"
    results = {}
    for cls in classes:
        report = next(reports.glob(f"TEST-*.{cls}.xml"))
        attributes = ElementTree.parse(report).getroot().attrib
        results[cls] = {key: int(attributes[key]) for key in ("tests", "skipped", "errors", "failures")}
        assert results[cls]["tests"] > 0 and all(results[cls][key] == 0 for key in ("skipped", "errors", "failures"))
    (run / "erp-regression.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
    print("PASS", sum(row["tests"] for row in results.values()), "ERP PostgreSQL regression tests", flush=True)


if __name__ == "__main__":
    try:
        priority.main(sys.modules[__name__])
    except KeyboardInterrupt:
        pass
