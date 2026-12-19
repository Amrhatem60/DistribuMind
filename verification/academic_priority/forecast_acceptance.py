"""Verify forecasting on an untouched restored academic backup and isolated loopback services."""

from datetime import date, timedelta
from hashlib import sha256
import json
import sys

import ai_acceptance as ai
import or_workspace as priority
import phase_e

BUILD_POINTER = "forecast-build.txt"
ADDITIONAL_VERSIONS = (44, 45, 46)
# This prefix is required by the existing Mock OTP alternate-port guard.
RUN_PREFIX = "bi-verify-"
ALTERNATE_PORTS = True
SUPER, ADMIN = phase_e.SUPER, phase_e.ADMIN
MANAGER = "demo.manager@distribumind.test"
BUYER = "demo.purchasing@distribumind.test"
DEMO_ADMIN = "demo.admin@distribumind.test"
BASE = "/api/v1/inventory/forecast"
ARCHIVE_SHA256 = "255a1c5ce2e5b16343534ad3d20cee6156ee8e3f42a42d6e9a5459d9d0d0f0d5"


def restore_disposable(run, pg, sql):
    source = priority.ROOT / "artifacts/academic-demo/backups/academic_demo_20261214T013336Z.backup"
    assert sha256(source.read_bytes()).hexdigest() == ARCHIVE_SHA256
    assert "dbname: academic_demo" in pg("pg_restore", "--list", str(source))
    pg("pg_restore", "--exit-on-error", "--single-transaction", "--no-owner", "--no-privileges",
       "-h", priority.HOST, "-p", str(priority.DB_PORT), "-U", priority.DB_USER, "-d", priority.DB_NAME, str(source))
    assert sql("SELECT count(*) FROM invoices") == "48"
    print("PASS verified academic archive restored without fixture changes", flush=True)


def check_legacy_login(sql, support, password, populated):
    assert not populated


def add_fixtures(sql, password, product):
    return None


def fingerprint(sql):
    return (priority.operational_fingerprint(sql), sql("""
        SELECT md5(concat(
            (SELECT jsonb_agg(to_jsonb(t) ORDER BY id) FROM purchase_orders t),
            (SELECT jsonb_agg(to_jsonb(t) ORDER BY id) FROM payments t),
            (SELECT jsonb_agg(to_jsonb(t) ORDER BY id) FROM returns t),
            (SELECT jsonb_agg(to_jsonb(t) ORDER BY id) FROM stock_transfers t)))
        """))


def browser_checks(run, env, support, product, site, end, manager, admin, service_failure):
    chrome = priority.launch(run, "chrome", [str(support.CHROME_EXE), "--headless=new", "--disable-gpu",
        "--no-sandbox", "--disable-background-networking", "--no-first-run",
        "--remote-debugging-address=127.0.0.1", f"--remote-debugging-port={priority.CHROME_PORT}",
        f"--user-data-dir={run / 'chrome'}", "about:blank"], env)
    browser = None
    try:
        support.wait_http(support.CHROME + "/json/list", chrome, "Chrome")
        browser = support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride", width=1600, height=1050, deviceScaleFactor=1, mobile=False)
        browser.go("/login")
        browser.actor(manager, "/demand-planning")
        browser.field("[name=productId]", product, "main")
        browser.field("[name=warehouseId]", site, "main")
        browser.js("document.querySelector('.forecast-assumptions summary').click()")
        browser.field("[name=leadTimeDays]", "3", "main")
        browser.field("[name=serviceLevel]", "90", "main")
        browser.button("Generate forecast", "main")
        browser.expect(browser.has("Forecasted demand", ".forecast-results"), "Forecast chart and KPIs")
        browser.expect("Boolean(document.querySelector('.forecast-results svg.recharts-surface'))", "Historical chart rendered")
        browser.expect(browser.has("Lead-time demand", ".forecast-planning"), "Inventory recommendations")
        browser.expect(browser.has("Selected MAE", ".forecast-results"), "Model evaluation")
        priority.shot(browser, run, "forecast-desktop")
        browser.js("document.querySelector('.forecast-comparison input').click()")
        browser.expect(browser.has("Ridge trend", ".forecast-results"), "Candidate comparison")
        browser.js("document.querySelector('.forecast-comparison').scrollIntoView({block:'center'})")
        priority.shot(browser, run, "forecast-backtesting")
        browser.js("document.querySelector('.forecast-planning').scrollIntoView({block:'center'})")
        priority.shot(browser, run, "forecast-inventory")
        browser.call("Emulation.setDeviceMetricsOverride", width=390, height=844, deviceScaleFactor=1, mobile=True)
        browser.js("document.querySelector('.sidebar-open .mobile-close')?.click()")
        browser.expect("document.querySelector('.sidebar').getBoundingClientRect().right <= 1",
                       "Mobile sidebar is offscreen")
        browser.js("document.querySelector('.forecast-results').scrollIntoView()")
        browser.expect("document.documentElement.scrollWidth <= innerWidth + 1", "No mobile page overflow")
        priority.shot(browser, run, "forecast-mobile")
        browser.field("[name=from]", end, "main")
        browser.expect("!document.querySelector('.forecast-results')", "Editing clears the prior forecast")
        browser.button("Generate forecast", "main")
        browser.expect(browser.has("Insufficient data", ".forecast-results"), "Insufficient data UI")
        browser.js("document.querySelector('.forecast-results').scrollIntoView()")
        priority.shot(browser, run, "forecast-insufficient")
        service_failure()
        browser.button("Generate forecast", "main")
        browser.expect(browser.has("Forecasting service unavailable", "main"), "Forecast outage UI")
        browser.go("/")
        browser.expect(browser.has("Business dashboard", ".page-content"), "Existing dashboard remains available")
        browser.actor(admin, "/demand-planning")
        browser.expect(browser.has("Your assigned roles do not grant access to this workspace."), "Direct route authorization")
    finally:
        if browser:
            browser.socket.close()
        if chrome.poll() is None:
            chrome.terminate()
            chrome.wait(timeout=15)


def smoke(run, env, sql, support, fixture, original):
    api = support.http.api
    manager_session, buyer_session, admin_session = (phase_e.login(api, email) for email in (MANAGER, BUYER, DEMO_ADMIN))
    manager, buyer, admin = (session["accessToken"] for session in (manager_session, buyer_session, admin_session))
    api("GET", BASE + "/options", expected=(401,))
    api("GET", BASE + "/options", admin, expected=(403,))
    options = api("GET", BASE + "/options", manager)[1]
    cutoff = date.fromisoformat(options["latestHistoryDate"])
    day_from = cutoff - timedelta(days=89)
    candidate = sql(f"""
        SELECT m.product_id,m.warehouse_id,sum(-m.quantity_delta) FROM stock_movements m
        JOIN products p ON p.id=m.product_id AND p.status='ACTIVE'
        JOIN warehouses w ON w.id=m.warehouse_id AND w.operational_active
        WHERE m.movement_type='ISSUE_OUT' AND m.reference_type='SALES_FULFILMENT'
          AND (m.created_at AT TIME ZONE 'Africa/Cairo')::date BETWEEN '{day_from}' AND '{cutoff}'
          AND EXISTS (SELECT 1 FROM stock_movements first
              WHERE first.product_id=m.product_id AND first.warehouse_id=m.warehouse_id
                AND (first.created_at AT TIME ZONE 'Africa/Cairo')::date <= '{cutoff - timedelta(days=42)}')
        GROUP BY 1,2 ORDER BY sum(-m.quantity_delta) DESC,1,2 LIMIT 1
        """)
    product, site, actual = candidate.split("|")
    other = next(w["id"] for w in options["warehouses"] if w["id"] != site)
    assert options["products"]
    payload = {"productId": product, "warehouseId": site, "from": str(day_from), "to": str(cutoff),
               "frequency": "DAILY", "horizon": 7, "leadTimeDays": 3, "serviceLevel": 90}
    prior = fingerprint(sql)
    baseline = api("POST", BASE, manager, payload)[1]
    (run / "daily-api.json").write_text(json.dumps(baseline, indent=2), encoding="utf8")
    assert baseline == api("POST", BASE, manager, payload)[1]
    result = baseline["result"]
    assert abs(sum(p["quantity"] or 0 for p in result["history"]) - float(actual)) < 1e-8
    stock = tuple(float(x) for x in sql(f"""SELECT quantity,reserved_qty,quantity-reserved_qty
         FROM stock_balances WHERE product_id='{product}' AND warehouse_id='{site}'""").split("|"))
    assert tuple(baseline["inventory"][name] for name in ("onHand", "reserved", "available")) == stock
    assert result["status"] == "FORECAST" and len(result["forecast"]) == 7, result["reason"]
    assert result["inventoryPlan"]["replenishment"] == max(0, result["total"] - stock[2])
    weekly = api("POST", BASE, manager, {**payload, "frequency": "WEEKLY", "horizon": 30})[1]["result"]
    assert sum(p["days"] for p in weekly["forecast"]) == 30
    long_range = api("POST", BASE, manager, {**payload, "horizon": 90})[1]["result"]
    assert long_range["status"] == "INSUFFICIENT_DATA" and long_range["total"] is None
    old = api("POST", BASE, manager, {**payload, "to": str(cutoff - timedelta(days=1))})[1]["result"]
    assert old["inventoryPlan"] is None
    api("POST", BASE, manager, {**payload, "to": "1900-01-01"}, expected=(400,))
    api("POST", BASE, manager, {**payload, "productId": "00000000-0000-0000-0000-000000000000"}, expected=(404,))
    api("POST", BASE, buyer, payload, expected=(404,))
    sql(f"""INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
        SELECT '{site}',buyer.id,'MEMBER',mgr.id,'Forecast scope acceptance on disposable restore'
        FROM users buyer CROSS JOIN users mgr WHERE buyer.email='{BUYER}' AND mgr.email='{MANAGER}'""")
    buyer_options = api("GET", BASE + "/options", buyer)[1]
    assert [x["id"] for x in buyer_options["warehouses"]] == [site]
    api("POST", BASE, buyer, {**payload, "warehouseId": other}, expected=(404,))
    pooled = api("POST", BASE, buyer, {**payload, "warehouseId": None})[1]
    assert pooled == baseline

    def service_failure():
        # Stop the dedicated child started by this runner, never a listener found by name or port.
        process = ai_process[0]
        process.terminate()
        process.wait(timeout=15)
        api("POST", BASE, manager, payload, expected=(503,))
        api("GET", "/api/v1/analytics/dashboard", manager)

    browser_checks(run, env, support, product, site, str(cutoff), manager_session, admin_session, service_failure)
    assert fingerprint(sql) == prior
    (run / "forecast-results.json").write_text(json.dumps({
        "dataset": "Restored synthetic ERP archive; no business history changes",
        "verifiedDemandUnits": actual, "daily": baseline, "weekly": weekly, "longHorizon": long_range,
        "security": {"anonymous": 401, "admin": 403, "unassignedPurchasing": 404, "outOfScope": 404,
                     "assignedPurchasing": 200, "invalidProduct": 404},
        "outage": {"forecast": 503, "coreDashboard": 200},
        "operationalFingerprintUnchanged": True,
    }, indent=2), encoding="utf8")
    print("PASS restored ERP history, scoped stock, forecast and advice, Chrome desktop/mobile, service outage and unchanged fingerprints")


def start_services(run, env, support):
    ai_process[:] = ai.start_services(run, env, support)
    return ai_process


ai_process = []
if __name__ == "__main__":
    assert "--fresh" in sys.argv and "--alternate-ports" in sys.argv and "--regression" not in sys.argv
    priority.MANAGER = MANAGER
    priority.main(sys.modules[__name__])

