"""Restore the academic backup into a guarded disposable cluster and run release acceptance."""

from hashlib import sha256
import json
from pathlib import Path
import os
import sys
from urllib.error import HTTPError
from urllib.request import Request, urlopen
from uuid import uuid4

import ai_acceptance as ai
import invoice_acceptance as invoices
import or_workspace as priority

FORMULATION_VERIFICATION = True
BUILD_POINTER = "final-build.txt"
RUN_PREFIX = "final-release-verify-"
ADDITIONAL_VERSIONS = (44, 45, 46)
SCRIPTS = Path(__file__).resolve().parent
configure_environment = invoices.configure_environment


def start_services(run, env, support):
    ai.AI_PORT = 18091
    ai.AI = "http://127.0.0.1:18091"
    return ai.start_services(run, env, support)


def restore_disposable(run, pg, sql):
    source = Path(os.environ["RELEASE_DEMO_BACKUP"]).resolve(strict=True)
    expected = (priority.ROOT / "artifacts/academic-demo/backups").resolve()
    assert source.parent == expected and source.suffix == ".backup"
    listing = pg("pg_restore", "--list", str(source))
    assert "dbname: academic_demo" in listing and "TABLE DATA public invoices" in listing
    pg("pg_restore", "--exit-on-error", "--single-transaction", "--no-owner", "--no-privileges",
       "-h", priority.HOST, "-p", str(priority.DB_PORT), "-U", priority.DB_USER,
       "-d", priority.DB_NAME, str(source))
    report = (SCRIPTS / "final_demo_reconciliation.sql").read_text(encoding="utf-8")
    (run / "backup.sha256").write_text(sha256(source.read_bytes()).hexdigest() + "  " + source.name)
    (run / "original-reconciliation.txt").write_text(sql(report), encoding="utf-8")
    assert sql("SELECT count(*) FROM invoices") == "48"
    snapshot_sql = """SELECT md5(string_agg(to_jsonb(t)::text,'|' ORDER BY invoice_id))
                      FROM invoice_documents t"""
    before = sql(snapshot_sql)
    for filename in ("persistent_demo_seed.sql", "persistent_demo_enrichment_v1.sql", "reconcile_demo_customer_credits.sql",
                     "reconcile_demo_customer_credits.sql"):
        sql((SCRIPTS / filename).read_text(encoding="utf-8"))
    assert sql(snapshot_sql) == before
    verified = sql(report)
    assert "financial_totals|140100.00|30011.00|50921.00|20910.00|529.00|366.00|109723.00|1841985.750000" in verified
    assert sql("""SELECT sum(n.amount-coalesce((SELECT sum(amount_delta) FROM sales_ar_settlements
                   WHERE credit_note_id=n.id),0)) FROM sales_customer_credits c JOIN credit_notes n ON n.id=c.credit_note_id""") == "163.00"
    (run / "reconciled-copy.txt").write_text(verified, encoding="utf-8")
    print("PASS archive restore, idempotent fixtures and additive EGP 163 customer credit reconciliation", flush=True)


def check_legacy_login(sql, support, password, populated):
    assert not populated


def add_fixtures(sql, password, product):
    return password


def account(sql, api, password, label, *roles):
    id_ = str(uuid4())
    email = f"final-{label}@example.test"
    names = ",".join(f"'{role}'" for role in roles)
    sql(f"""INSERT INTO users(id,full_name,email,password_hash) VALUES
           ('{id_}','Final {label}','{email}',crypt('{password}',gen_salt('bf')));
           INSERT INTO user_roles SELECT '{id_}',id FROM roles WHERE name IN ({names});""")
    return id_, api("POST", "/auth/login", body={"email": email, "password": password})[1]


def smoke(run, env, sql, support, password, original):
    phase_c = invoices.stabilize_support(support)
    api = support.http.api
    actors = {}
    make_account = lambda label, *roles: account(sql, api, password, label, *roles)
    buyer, reviewer, admin, root = (make_account(label, *roles) for label, roles in (
        ("buyer", ("PURCHASING", "WAREHOUSE", "MANAGER")), ("reviewer", ("MANAGER",)),
        ("admin", ("ADMIN",)), ("super", ("SUPER_ADMIN",))))
    reviewer_token, admin_token, root_token = (actor[1]["accessToken"] for actor in (reviewer, admin, root))
    period = "from=2026-12-01&to=2026-12-14"
    def get(path, token=reviewer_token, expected=(200,)):
        return api("GET", "/api/v1" + path, token, expected=expected)[1]
    get("/analytics/dashboard", None, (401,))
    get("/analytics/intelligence?" + period, admin_token, (403,))
    get("/analytics/intelligence?" + period, root_token)
    dashboard = get("/analytics/dashboard?" + period)
    profitability = get("/analytics/profitability?" + period)
    bi = get("/analytics/intelligence?" + period)
    assert dashboard["invoicedSales"] == profitability["issuedHeaderSales"] == bi["sales"]["current"]["billed"] == 25922
    assert (profitability["invoicedSales"], profitability["headerLineDifference"], profitability["costOfGoods"],
            profitability["grossProfit"], profitability["grossMarginPercent"]) == (22140, 3782, 7302, 14838, 67.02)
    assert bi["sales"]["current"]["net"] == 25631 and bi["sales"]["current"]["cost"] is None
    historical = get("/analytics/intelligence?from=2026-07-01&to=2026-12-14")
    assert historical["sales"]["current"]["billed"] == 140100 and historical["receivables"]["outstanding"] == 109723
    chat = api("POST", "/api/v1/assistant/conversations", reviewer_token, expected=(201,))[1]
    answer = api("POST", f"/api/v1/assistant/conversations/{chat['id']}/messages", reviewer_token,
                 {"text": "Net sales from 2026-12-01 to 2026-12-14", "requestId": str(uuid4())})[1]["history"]["messages"][-1]
    assert answer["responseSource"] == "simulated" and next(x["value"] for x in answer["metrics"]
                                                           if x["name"] == "Net invoiced sales") == 25631
    results = {"december": {"headerSales": 25922, "lineSales": 22140, "headerLineDifference": 3782,
                             "netSales": 25631, "lineCOGS": 7302, "lineContribution": 14838},
               "assistantReconciled": True}

    process = priority.launch(run, "chrome", [str(support.CHROME_EXE), "--headless=new", "--disable-gpu", "--no-first-run",
                              "--remote-debugging-address=127.0.0.1", f"--remote-debugging-port={priority.CHROME_PORT}",
                              f"--user-data-dir={run / 'chrome'}", "about:blank"], env)
    browser = None
    staged = {}
    try:
        support.wait_http(support.CHROME + "/json/list", process, "Chrome")
        browser = support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=1080, deviceScaleFactor=1, mobile=False)
        browser.go("/login")
        for name, route, expected in (("dashboard", "/", "Business dashboard"),
                                      ("profitability", "/profitability", "recorded lines only"),
                                      ("bi", "/analytics/intelligence", "Sales performance"),
                                      ("assistant", "/assistant", "Net sales from")):
            browser.actor(reviewer[1], route)
            browser.expect(browser.has(expected, ".page-content"), expected)
            priority.shot(browser, run, name)
        browser.actor(admin[1], "/analytics/intelligence")
        browser.expect(browser.has("do not grant access", ".page-content"), "Ordinary Admin denied BI")
        browser.actor(root[1], "/analytics/intelligence")
        browser.expect(browser.has("Sales performance", ".bi"), "Super Admin oversight")
        priority.shot(browser, run, "super-admin-bi")
        browser.actor(reviewer[1], "/operations-research")
        for model, objective in (("TRANSPORTATION", "3,100 EGP"), ("LINEAR", "420 EGP"), ("WAREHOUSE", "320 EGP"),
                                 ("RESOURCE", "2,960 EGP"), ("EOQ", "2,000 EGP / year")):
            browser.field(".or-fields label:first-child select", model, "form")
            browser.button("Load demonstration")
            browser.button("Solve scenario")
            browser.expect(browser.has(objective, ".or-output"), model + " objective")
            browser.expect(browser.has("At the optimal solution", ".or-formulation"), model + " substitution")
            if model == "TRANSPORTATION":
                browser.expect(browser.has("6,000 EGP", ".or-output"), "Transportation baseline")
            if model == "EOQ":
                browser.expect(browser.has("Verified order size 1,000", ".or-formulation"), "EOQ quantity")
            if model in ("TRANSPORTATION", "EOQ"):
                browser.js("document.querySelector('.or-formulation').scrollIntoView({block:'start',behavior:'instant'})")
                priority.shot(browser, run, model.lower() + "-formulation")
        browser.actor(reviewer[1], "/what-if")
        browser.expect("document.querySelector('.page-content h1')?.innerText.toLowerCase().includes('what')", "What-If workspace")
        priority.shot(browser, run, "what-if")
        results["recordingCapability"] = browser.js("""({
          displayCapture: !!navigator.mediaDevices?.getDisplayMedia,
          browserMp4: typeof MediaRecorder !== 'undefined' && MediaRecorder.isTypeSupported('video/mp4;codecs=avc1.420034')
        })""")

        def seed():
            accounts, site, product, customer, vehicle = phase_c.fixtures(sql)
            staged.update(accounts=accounts, site=site, product=product, customer=customer)
            sql(f"""INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
                    VALUES ('{site}','{buyer[0]}','MEMBER','{accounts['warehouse'][0]}','Release receiving fixture')""")
            supplier = sql("SELECT id FROM suppliers WHERE active ORDER BY id LIMIT 1")
            day = sql("SELECT current_date")
            def call(role, method, path, body=None, expected=(200,)):
                session = {"buyer": buyer, "reviewer": reviewer, "warehouse": accounts["warehouse"]}[role][1]
                return api(method, "/api/v1" + path, session["accessToken"], body, expected)[1]
            po = call("buyer", "POST", "/purchase-orders", {"supplierId": supplier, "orderDate": day,
                      "items": [{"productId": product, "quantity": 20, "unitCost": 12}]}, (201,))
            path = "/purchase-orders/" + po["id"]
            call("buyer", "POST", path + "/receiving-plans", {"defaultWarehouseId": site, "allocations": [],
                                                              "reason": "Final release receiving workflow"}, (201,))
            call("buyer", "POST", path + "/submit")
            call("buyer", "POST", path + "/approve", expected=(409,))
            call("reviewer", "POST", path + "/approve")
            receipt = call("warehouse", "POST", "/goods-receipts", {"purchaseOrderId": po["id"], "warehouseId": site,
                           "receivedDate": day, "items": [{"purchaseOrderItemId": po["items"][0]["id"],
                                                          "receivedQuantity": 20, "acceptedQuantity": 20}]}, (201,))
            call("warehouse", "POST", f"/goods-receipts/{receipt['id']}/post")
            results["procurement"] = {"purchaseOrder": po["poNumber"], "receiptId": receipt["id"],
                                      "beforeStock": "100.000|0.000|1200.000000", "afterStock": balance()}
            assert results["procurement"]["afterStock"] == "120.000|0.000|1440.000000"
            browser.actor(accounts["warehouse"][1], "/goods-receipts")
            receipt_number = sql(f"SELECT receipt_number FROM goods_receipts WHERE id='{receipt['id']}'")
            browser.expect("document.querySelectorAll('tbody tr').length >= 20", "Receipt list populated")
            if not browser.js(browser.has(receipt_number, "tbody")):
                browser.button("Next", ".page-content")
            browser.expect(browser.has(receipt_number, "tbody"), "New posted receipt in Chrome")
            priority.shot(browser, run, "goods-receipt")
            return accounts, site, product, customer, vehicle

        def balance():
            return sql(f"""SELECT quantity,reserved_qty,known_value FROM stock_balances
                           WHERE warehouse_id='{staged['site']}' AND product_id='{staged['product']}'""")

        def checkpoint(stage, call, order, shipment, related, active_browser):
            results[stage] = {"stock": balance(), "order": order, "shipment": shipment, "ref": related}
            if stage in {"confirmed", "packed"}:
                assert balance() == "120.000|80.000|1440.000000"
            if stage == "packed":
                order_info = call("warehouse", "GET", f"/sales-orders/{order}")
                req = Request(priority.API + f"/api/v1/sales-orders/{order}/fulfil",
                              data=json.dumps({"expectedVersion": order_info["order"]["version"],
                                              "items": [{"orderItemId": order_info["items"][0]["id"], "quantity": 50}]}).encode(),
                              headers={"Content-Type": "application/json", "Idempotency-Key": str(uuid4()),
                                       "Authorization": "Bearer " + staged["accounts"]["warehouse"][1]["accessToken"]})
                try:
                    with urlopen(req, timeout=10):
                        raise AssertionError("Unsafe direct fulfilment allowed")
                except HTTPError as exc:
                    assert exc.code == 409 and "packed shipment" in exc.read().decode()
            if stage == "dispatched":
                call("warehouse", "POST", f"/delivery-plans/{related}/dispatch")
                assert balance() == "70.000|30.000|840.000000"
                assert sql(f"""SELECT count(*),sum(o.carrying_value_delta) FROM fulfilment_items i
                    JOIN inventory_operations o ON o.id=i.inventory_operation_id WHERE i.fulfilment_id='{shipment}'""") == "1|-600.000000"
                assert sql(f"""SELECT count(*) FROM audit_events WHERE entity_id='{shipment}'
                    AND action='SALES_FULFILMENT_POSTED'""") == "1"
                priority.shot(active_browser, run, "dispatch-stock-issue")
            if stage == "delivered":
                call("warehouse", "POST", f"/delivery-plans/{related}/complete")
            if stage == "paid":
                invoice = call("finance", "GET", f"/invoices/{related}")["invoice"]
                assert invoice["total"] == 1000 and invoice["outstanding"] == 0
                call("finance", "POST", "/invoices", {"salesOrderId": order, "fulfilmentIds": [shipment]}, (409,))
                results["paid"].update(invoice)
                priority.shot(active_browser, run, "payment")

        def draft_check(invoice, token):
            get(f"/invoices/{invoice}/document", token, (404,))

        results["orderToCash"] = phase_c.browser_workflow(run, seed, sql, draft_check, checkpoint, 120)
        finance = staged["accounts"]["finance"]
        finance_token = finance[1]["accessToken"]
        issued = results["paid"]
        credits = get(f"/customers/{staged['customer']}/credits", finance_token)
        assert any(credit["remaining"] == 60 for credit in credits)
        browser.actor(finance[1], "/invoices")
        browser.button("View", "tbody tr", issued["number"])
        browser.button("Preview printable invoice", "dialog")
        download = invoices.download(browser, run, issued["number"])
        invoices.pdf_check(download, 1, (issued["number"], "EGP 1,000.00"), item_marker="C3-SKU")
        priority.shot(browser, run, "issued-invoice")
        results["transfer"] = transfer(sql, api, browser, run, make_account, staged)
    finally:
        if browser:
            browser.socket.close()
        if process.poll() is None:
            process.terminate()
            process.wait(timeout=15)
    (run / "final-results.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
    print("PASS restored release transaction, read scopes, reports, Browser PDF, and transfer", flush=True)


def transfer(sql, api, browser, run, account, stage):
    source = stage["site"]
    product = stage["product"]
    reviewer, _ = stage["accounts"]["warehouse"]
    staff = account("transfer-staff", "WAREHOUSE")
    destination_user = account("transfer-destination", "WAREHOUSE")
    destination = str(uuid4())
    sql(f"""BEGIN;
            INSERT INTO warehouses(id,code,name,address,active,created_at,updated_at)
            VALUES ('{destination}','FINAL-DST','Final transfer destination','Synthetic',true,now(),now());
            INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
            VALUES ('{source}','{staff[0]}','MEMBER','{reviewer}','Release transfer'),
                   ('{destination}','{destination_user[0]}','PRIMARY_MANAGER','{reviewer}','Release transfer');
            UPDATE warehouses SET operational_active=true WHERE id='{destination}';
            COMMIT;""")
    base = "/api/v1/inventory/transfers"
    created = api("POST", base, staff[1]["accessToken"], {"sourceWarehouseId": source,
                  "destinationWarehouseId": destination, "items": [{"productId": product, "quantity": 10}]}, (201,))[1]
    path = base + f"/{created['id']}/commands/"
    def command(actor, action, expect=(200,), **extra):
        return api("POST", path + action, actor["accessToken"], {"commandId": str(uuid4()), "revision": 1, **extra}, expect)[1]
    command(staff[1], "RESERVE")
    command(staff[1], "RELEASE", (404,))
    command(stage["accounts"]["warehouse"][1], "RELEASE")
    command(staff[1], "DISPATCH", custodian="Synthetic release courier", evidence="Verified handover")
    command(destination_user[1], "RECEIVE", evidence="Verified receipt of ten units",
            lines=[{"lineId": created["items"][0]["id"], "quantity": 10}])
    done = command(stage["accounts"]["warehouse"][1], "CLOSE", evidence="Verified zero remaining custody")
    assert done["status"] == "CLOSED" and done["custody"][0]["remainingValue"] == 0
    assert sql(f"SELECT known_value FROM stock_balances WHERE warehouse_id='{destination}' AND product_id='{product}'") == "120.000000"
    browser.actor(stage["accounts"]["warehouse"][1], "/inventory")
    browser.button("Transfers")
    browser.expect(browser.has("Final transfer destination", "tbody"), "Closed transfer in Chrome")
    priority.shot(browser, run, "closed-transfer")
    return {"status": done["status"], "quantity": 10, "value": 120, "id": done["id"]}


if __name__ == "__main__":
    priority.main(sys.modules[__name__])
