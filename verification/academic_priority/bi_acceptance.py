"""Verify or preview BI using the isolated academic priority PostgreSQL and Chrome services."""

from datetime import date, timedelta
from decimal import Decimal
import json
from pathlib import Path
import sys
from urllib.parse import urlencode
from uuid import uuid4

import invoice_acceptance
import or_workspace as priority
import phase_e

BUILD_POINTER = "bi-build.txt"
ADDITIONAL_VERSIONS = (44, 45, 46)
RUN_PREFIX = "bi-verify-"
ALTERNATE_PORTS = True
SUPER, ADMIN = phase_e.SUPER, phase_e.ADMIN
regression = phase_e.regression
configure_environment = invoice_acceptance.configure_environment
check_legacy_login = phase_e.check_legacy_login
add_fixtures = invoice_acceptance.add_fixtures
ROUTE = "/analytics/intelligence"
REPORT = "/api/v1" + ROUTE
DEMO_CUSTOMER = "Cairo Wholesale (BI demo)"
VALUE = {"mode": "CONTRIBUTION", "basis": "NOMINAL", "timing": "FRACTIONAL", "ratePercent": 25,
         "entries": [{"label": "Collection", "amount": 100000, "years": 0.5},
                     {"label": "Product cost", "amount": -90000, "years": 0}]}


def populate_preview(sql, fixture, run):
    customer, order, other_order, item, fulfilment, fulfilled, invoice, other_invoice, prior, payment, returned = (
        str(uuid4()) for _ in range(11))
    fixture.update(customer=customer, invoice=invoice, other_invoice=other_invoice)
    product, site, other = (fixture[x] for x in ("product", "site", "other"))
    sql(f"""BEGIN;
        INSERT INTO customers(id,code,name,credit_limit) VALUES ('{customer}','BI-CUSTOMER','{DEMO_CUSTOMER}',1500);
        INSERT INTO sales_orders(id,order_number,customer_id,warehouse_id,order_date,status,total_amount)
          VALUES ('{order}','BI-ORDER','{customer}','{site}',current_date-45,'INVOICED',1000),
                 ('{other_order}','BI-OTHER','{customer}','{other}',current_date-14,'INVOICED',300);
        INSERT INTO sales_order_items(id,sales_order_id,product_id,quantity,unit_price,line_total,fulfilled_qty,invoiced_qty)
          VALUES ('{item}','{order}','{product}',10,100,1000,10,10);
        INSERT INTO fulfilments(id,fulfilment_number,sales_order_id,warehouse_id,status)
          VALUES ('{fulfilment}','BI-FULFILMENT','{order}','{site}','FULFILLED');
        INSERT INTO fulfilment_items(id,fulfilment_id,sales_order_item_id,product_id,quantity,unit_cost,fulfilled_before)
          VALUES ('{fulfilled}','{fulfilment}','{item}','{product}',10,60,0);
        INSERT INTO invoices(id,invoice_number,customer_id,sales_order_id,issue_date,due_date,total_amount,status)
          VALUES ('{invoice}','BI-1001','{customer}','{order}',current_date-45,current_date-30,1000,'PARTIALLY_PAID'),
                 ('{other_invoice}','BI-1002','{customer}','{other_order}',current_date-14,current_date+16,300,'UNPAID'),
                 ('{prior}','BI-PRIOR','{customer}','{order}',current_date-115,current_date-85,500,'PAID');
        INSERT INTO invoice_items(invoice_id,fulfilment_item_id,product_id,quantity,unit_price,line_total)
          VALUES ('{invoice}','{fulfilled}','{product}',10,100,1000),
                 ('{other_invoice}',null,'{product}',3,100,300),
                 ('{prior}',null,'{product}',5,100,500);
        INSERT INTO returns(id,return_number,customer_id,sales_order_id,invoice_id,status)
          VALUES ('{returned}','BI-RETURN','{customer}','{order}','{invoice}','APPROVED');
        WITH line AS (
          INSERT INTO return_items(return_id,product_id,sales_order_item_id,quantity,disposition,restock_warehouse_id)
          VALUES ('{returned}','{product}','{item}',1,'RESTOCKABLE','{site}') RETURNING id
        )
        INSERT INTO sales_return_custody(return_item_id,warehouse_id,disposition,quantity,original_value,received_by)
          SELECT line.id,'{site}','RESTOCKABLE',1,60,u.id FROM line,users u WHERE u.email='{priority.MANAGER}';
        INSERT INTO credit_notes(credit_note_number,invoice_id,return_id,amount,created_at)
          VALUES ('BI-CREDIT','{invoice}','{returned}',100,now()-interval '10 days');
        INSERT INTO payments(id,payment_number,customer_id,payment_date,amount)
          VALUES ('{payment}','BI-RECEIPT','{customer}',current_date-8,800);
        INSERT INTO payment_allocations(payment_id,invoice_id,allocated_amount)
          VALUES ('{payment}','{invoice}',250),('{payment}','{prior}',500);
        WITH plan AS (
          INSERT INTO delivery_plans(plan_number,planned_date,status)
          VALUES ('BI-DELIVERY',current_date-40,'COMPLETED') RETURNING id
        )
        INSERT INTO delivery_stops(plan_id,sales_order_id,stop_sequence,status,delivered_at)
          SELECT id,'{order}',1,'DELIVERED',current_date-40 FROM plan;
        WITH purchase AS (
          INSERT INTO purchase_orders(po_number,supplier_id,order_date,status,subtotal,prepared_by)
          VALUES ('BI-PURCHASE','{fixture["supplier"]}',current_date-12,'PARTIALLY_RECEIVED',80,'{fixture["buyer"]}')
          RETURNING id
        ), line AS (
          INSERT INTO purchase_order_items(purchase_order_id,product_id,quantity,unit_cost,line_total)
          SELECT id,'{product}',10,8,80 FROM purchase RETURNING id
        ), receipt AS (
          INSERT INTO goods_receipts(id,receipt_number,purchase_order_id,received_date,warehouse_id,status,created_at,updated_at)
          SELECT gen_random_uuid(),'BI-RECEIPT',id,current_date-5,'{site}','POSTED',now(),now() FROM purchase
          RETURNING id
        )
        INSERT INTO goods_receipt_items(id,goods_receipt_id,purchase_order_item_id,received_quantity,accepted_quantity)
          SELECT gen_random_uuid(),receipt.id,line.id,4,4 FROM line,receipt;
        COMMIT;""")
    invoice_acceptance.populate_preview(sql, fixture, run)


def fingerprint(sql, columns):
    return phase_e.fingerprint(lambda statement: sql(statement.replace("version::integer <= 39", "version::integer <= 46")),
                               columns)


def prepare_upgrade(sql, start_backend, password, support):
    base = Path((priority.ARTIFACTS / "invoice-build.txt").read_text(encoding="utf-8-sig").strip()).resolve(strict=True)
    assert base.is_relative_to(priority.ARTIFACTS.resolve())
    jar = base / "target/distribumind-backend-0.1.0.jar"
    priority.verify_package(jar, ADDITIONAL_VERSIONS)
    backend = start_backend("baseline-v46", jar)
    product = priority.fixtures(sql, password)
    fixture = add_fixtures(sql, password, product)
    columns = phase_e.original_columns(sql)
    before = fingerprint(sql, columns)
    backend.terminate()
    backend.wait(timeout=15)
    return product, (columns, before), fixture


def verify_original(sql, original):
    columns, before = original
    assert fingerprint(sql, columns) == before, "Existing table data or Flyway history changed"
    print(f"PASS populated V46 preserved {len(columns)} table fingerprints", flush=True)


def amount(value, expected):
    assert value is not None and Decimal(str(value)) == Decimal(expected), (value, expected)


def api_checks(api, sql, fixture, manager, finance, admin, super_admin):
    current = date.fromisoformat(sql("SELECT (now() AT TIME ZONE 'Africa/Cairo')::date"))
    start = current - timedelta(days=89)
    token, finance_token = manager["accessToken"], finance["accessToken"]

    def report(actor=token, expected=(200,), **filters):
        query = urlencode({"from": start, "to": current, **filters})
        return api("GET", f"{REPORT}?{query}", actor, expected=expected)[1]

    warehouse_user = phase_e.login(api, phase_e.KEEPER)
    for session in (warehouse_user, admin):
        denied = session["accessToken"]
        report(denied, expected=(403,), warehouse=fixture["other"])
        api("POST", REPORT + "/value", denied, VALUE, expected=(403,))
    api("GET", f"{REPORT}?from={start}&to={current}", expected=(401,))
    report(warehouse=str(uuid4()), expected=(404,))
    report(**{"from": current + timedelta(days=1)}, expected=(400,))
    scoped = report(finance_token, warehouse=fixture["site"], customer=fixture["customer"], product=fixture["product"])
    sales = scoped["sales"]
    for key, expected in {"billed": "1000", "credits": "100", "net": "900", "cost": "540",
                          "contribution": "360", "margin": "40"}.items():
        amount(sales["current"][key], expected)
    assert sales["current"]["invoiceLines"] == 1 and sales["current"]["adjustments"] == 1
    assert sales["quantities"] == [{"unit": "EA", "quantity": 10}]
    amount(sales["growth"], "80")
    amount(sales["products"][0]["amounts"]["contribution"], "360")
    amount(sales["customers"][0]["amounts"]["contribution"], "360")
    amount(scoped["receivables"]["outstanding"], "650")
    amount(scoped["receivables"]["overdue"], "650")
    assert scoped["receivables"]["invoiceCount"] == 1
    assert sorted(scoped["receivables"]["aging"].values()) == [0, 0, 0, 0, 650]
    assert scoped["cash"] is None
    assert scoped["delivery"][0]["delivered"] == scoped["delivery"][0]["on_time"] == 1
    amount(scoped["procurement"]["receipts"][0]["received_value"], "32")
    amount(scoped["procurement"]["suppliers"][0]["accepted"], "4")
    assert scoped["procurement"]["commitments"] == []
    company = report(customer=fixture["customer"])
    amount(company["sales"]["current"]["net"], "1200")
    assert company["sales"]["current"]["cost"] is None
    assert company["sales"]["current"]["missingCost"] == 1
    amount(company["receivables"]["outstanding"], "950")
    amount(company["receivables"]["upcoming"][(current + timedelta(days=16)).isoformat()], "300")
    amount(company["credit"]["account"]["exposure"], "950")
    amount(company["credit"]["utilization"], "63.33")
    amount(company["cash"]["received"], "800")
    amount(company["cash"]["allocated"], "750")
    amount(company["cash"]["unapplied"], "50")
    amount(company["cash"]["allocationPercent"], "93.75")
    amount(company["procurement"]["commitments"][0]["commitment"], "48")
    empty = report(customer=str(uuid4()), warehouse=fixture["site"], expected=(404,))
    assert empty
    empty = report(warehouse=fixture["other"], product=str(uuid4()))
    assert empty["sales"]["growth"] is None
    value = api("POST", REPORT + "/value", token, VALUE)[1]
    amount(value["nominalTotal"], "10000")
    amount(value["equivalentTotal"], "-557.28")
    amount(value["values"][0]["equivalent"], "89442.72")
    api("POST", REPORT + "/value", token, {**VALUE, "ratePercent": -100}, expected=(400,))
    early = api("POST", REPORT + "/early-payment", token, {
        "basis": "NOMINAL", "amount": 125, "discountPercent": 20, "ratePercent": 25, "asOf": str(current),
        "early": str(current), "normal": str(current + timedelta(days=365))
    })[1]
    amount(early["benefit"], "0")
    amount(early["breakEvenDiscountPercent"], "20")
    transport = {"type": "TRANSPORTATION", "quantityUnit": "units", "objectiveUnit": "EGP",
                 "baseline": {"Cairo": 0, "Giza": 0, "Alexandria": 500},
                 "allocation": {"integer": True,
                                "sources": [{"name": "Cairo", "capacity": 200}, {"name": "Giza", "capacity": 400},
                                            {"name": "Alexandria", "capacity": 1000}],
                                "demands": [{"name": "Hub", "quantity": 500}],
                                "routes": [{"name": "Cairo", "source": "Cairo", "demand": "Hub", "unitCost": 5},
                                           {"name": "Giza", "source": "Giza", "demand": "Hub", "unitCost": 7},
                                           {"name": "Alexandria", "source": "Alexandria", "demand": "Hub", "unitCost": 12}]}}
    optimum = api("POST", priority.SOLVE, token, transport)[1]
    assert optimum["status"] == "OPTIMAL" and optimum["objective"] == 3100
    assert optimum["comparison"]["baselineObjective"] == 6000
    verify_authority(api, fixture, admin, super_admin, warehouse_user, report, transport)
    return {"scope": scoped, "company": company, "demo": value, "earlyPayment": early, "transportation": optimum}


def verify_authority(api, fixture, admin, super_admin, keeper, report, transport):
    root, ordinary, warehouse = (session["accessToken"] for session in (super_admin, admin, keeper))
    assert super_admin["user"]["roles"] == ["SUPER_ADMIN"]
    root_report = report(root, warehouse=fixture["other"])
    amount(root_report["sales"]["current"]["net"], "300")
    for path in ("/analytics/dashboard", "/inventory/balances", "/sales-orders",
                 "/purchase-orders", "/goods-receipts", "/customers", "/price-lists", "/payments",
                 "/delivery-plans", "/returns", "/vehicles", "/assistant/conversations"):
        api("GET", "/api/v1" + path, root)
    api("GET", "/api/v1/analytics/dashboard/summary", root, expected=(503,))
    api("GET", f"/api/v1/invoices/{fixture['invoice']}", root)
    assert api("GET", "/api/v1/analytics/dashboard", ordinary)[1]["invoicedSales"] > 0
    api("GET", f"/api/v1/invoices/{fixture['invoice']}", ordinary, expected=(403,))
    api("GET", f"/api/v1/warehouses/{fixture['other']}", warehouse, expected=(404,))
    api("GET", f"/api/v1/warehouses/{fixture['site']}", warehouse)
    for token in (root, ordinary):
        result = api("POST", priority.SOLVE, token, transport)[1]
        assert result["objective"] == 3100 and result["comparison"]["baselineObjective"] == 6000
        api("POST", f"/api/v1/purchase-orders/{fixture['open_order']}/approve", token, expected=(403,))
        api("POST", f"/api/v1/invoices/{fixture['invoice']}/void", token,
            {"reason": "Synthetic authorization check"}, expected=(403,))
    api("POST", priority.SOLVE, warehouse, transport, expected=(403,))
    buyer = phase_e.login(api, phase_e.BUYER)
    buyer_token = buyer["accessToken"]
    independent = api("POST", f"/api/v1/purchase-orders/{fixture['open_order']}/approve",
                      buyer_token, expected=(409,))[1]
    assert "different manager" in independent["error"]
    profile = buyer["user"]
    api("PATCH", "/api/v1/users/" + profile["id"], root, {
        "fullName": profile["fullName"], "email": profile["email"], "roles": ["PURCHASING"]
    })
    api("GET", "/auth/me", buyer_token, expected=(401,))


def smoke(run, env, sql, support, fixture, original):
    if original:
        populate_preview(sql, fixture, run)
    api = support.http.api
    manager, finance = (phase_e.login(api, email) for email in (priority.MANAGER, priority.FINANCE))
    admin, super_admin = phase_e.auth_checks(api, sql)
    tables = ("invoices", "invoice_items", "invoice_documents", "sales_orders", "sales_order_items", "returns",
              "return_items", "credit_notes", "stock_balances", "stock_movements", "inventory_operations",
              "payments", "payment_allocations", "sales_ar_settlements", "purchase_orders", "goods_receipts")
    columns = {table: cols for table, cols in phase_e.original_columns(sql).items() if table in tables}
    before = fingerprint(sql, columns)
    results = api_checks(api, sql, fixture, manager, finance, admin, super_admin)
    process = priority.launch(run, "chrome", [str(support.CHROME_EXE), "--headless=new", "--disable-gpu", "--no-first-run",
                              "--remote-debugging-address=127.0.0.1", f"--remote-debugging-port={priority.CHROME_PORT}",
                              f"--user-data-dir={run / 'chrome'}", "about:blank"], env)
    browser = None
    try:
        support.wait_http(support.CHROME + "/json/list", process, "Chrome")
        browser = support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride", width=1440, height=1080, deviceScaleFactor=1, mobile=False)
        browser.go("/login")
        browser.actor(super_admin, "/")
        browser.expect(browser.has("Business dashboard", ".page-content"), "Super Admin dashboard")
        browser.expect(browser.has("Issued invoices", ".page-content"), "Dashboard uses persisted transactions")
        browser.expect("Boolean(document.querySelector('nav a[href=\"/operations-research\"]'))", "Super Admin OR navigation")
        browser.expect("Boolean(document.querySelector('nav a[href=\"/assistant\"]'))", "Super Admin assistant navigation")
        priority.shot(browser, run, "super-admin-dashboard")
        browser.go(ROUTE)
        browser.expect(browser.has("Sales performance", ".bi"), "Super Admin BI report")
        browser.actor(manager, ROUTE)
        browser.expect(browser.has("Sales performance", ".bi"), "ERP analytics loaded")
        original_from = browser.js("document.querySelector('.bi-filters [name=from]').value")
        original_to = browser.js("document.querySelector('.bi-filters [name=to]').value")
        browser.field('input[name="from"]', "2000-01-01", ".bi-filters")
        browser.button("Apply filters", ".bi")
        browser.expect(browser.has("up to 367", ".bi-error"), "Invalid range shows report error")
        browser.field('input[name="to"]', "2000-01-31", ".bi-filters")
        browser.button("Apply filters", ".bi")
        browser.expect(browser.has("No chartable records", ".bi"), "Empty activity period")
        browser.field('input[name="to"]', original_to, ".bi-filters")
        browser.field('input[name="from"]', original_from, ".bi-filters")
        browser.field('select[name="warehouse"]', fixture["site"], ".bi-filters")
        browser.field('select[name="customer"]', fixture["customer"], ".bi-filters")
        browser.field('select[name="product"]', fixture["product"], ".bi-filters")
        browser.js("""(() => {
            const fetch = window.fetch.bind(window)
            window.fetch = (url, ...values) => String(url).includes('/analytics/intelligence?')
              ? new Promise(resolve => setTimeout(resolve, 700)).then(() => fetch(url, ...values))
              : fetch(url, ...values)
        })()""")
        browser.button("Apply filters", ".bi")
        browser.expect(browser.has("Loading authorized ERP records", ".bi"), "BI loading state")
        browser.expect(browser.has("900.00", ".bi-metrics"), "Filtered net sales")
        browser.expect("Boolean(document.querySelector('.bi .recharts-line'))", "Rendered chart")
        priority.shot(browser, run, "business-analytics")
        browser.button("Profitability", ".bi")
        browser.expect(browser.has("360.00", ".bi-metrics"), "Historical contribution")
        priority.shot(browser, run, "profitability")
        browser.button("Receivables & cash", ".bi")
        browser.expect(browser.has("650.00", ".bi-metrics"), "Receivables aging")
        priority.shot(browser, run, "receivables-aging")
        browser.button("Time value of money", ".bi")
        browser.button("Load illustrative sale", ".bi > div:not([hidden])")
        browser.button("Calculate", ".bi > div:not([hidden])")
        browser.expect(browser.has("89,442.72", ".bi-result") + " && " + browser.has("557.28", ".bi-result"), "Half-year illustration")
        priority.shot(browser, run, "time-value-of-money")
        browser.button("Early payment", ".bi")
        browser.button("Load illustrative offer", ".bi > div:not([hidden])")
        browser.button("Compare collections", ".bi > div:not([hidden])")
        browser.expect(browser.has("higher present value", ".bi > div:not([hidden])"), "Early payment recommendation")
        priority.shot(browser, run, "early-payment")
        browser.call("Emulation.setDeviceMetricsOverride", width=390, height=844, deviceScaleFactor=1, mobile=True)
        browser.expect("document.documentElement.scrollWidth <= innerWidth + 1", "Responsive width")
        priority.shot(browser, run, "mobile")
        browser.call("Emulation.clearDeviceMetricsOverride")
        browser.actor(admin, ROUTE)
        browser.expect(browser.has("Your assigned roles do not grant access", ".page-content"), "Admin direct BI route blocked")
        browser.go("/operations-research")
        browser.expect("Boolean(document.querySelector('.or-workspace'))", "Admin advisory OR workspace")
        browser.actor(finance, "/invoices")
        browser.button("View", "tbody tr", invoice_acceptance.DEMO_NUMBER)
        browser.button("Preview printable invoice", "dialog")
        browser.expect("Boolean(document.querySelector('.invoice-preview iframe[src^=\"blob:\"]'))", "Printable invoice preview")
        downloadable = invoice_acceptance.download(browser, run, invoice_acceptance.DEMO_NUMBER)
        invoice_acceptance.pdf_check(downloadable, 2, (invoice_acceptance.DEMO_NUMBER, invoice_acceptance.BRAND),
                                     branding=True, item_marker="OR-DEMO-SKU", item_count=65)
    finally:
        if browser:
            browser.socket.close()
        if process.poll() is None:
            process.terminate()
            process.wait(timeout=15)
    assert fingerprint(sql, columns) == before, "BI requests changed business records"
    (run / "bi-results.json").write_text(json.dumps(results, indent=2), encoding="utf-8")
    print("PASS BI math, filtered ERP reports, authorization, read-only records and Chrome evidence", flush=True)


if __name__ == "__main__":
    try:
        priority.main(sys.modules[__name__])
    except KeyboardInterrupt:
        pass
