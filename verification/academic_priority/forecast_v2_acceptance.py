"""Run Demand Forecasting V2 on its own guarded loopback services."""

from datetime import date, timedelta
import json
import socket
import sys

import ai_acceptance as ai
import forecast_acceptance as v1
import or_workspace as priority

BUILD_POINTER = "forecast-v2-build.txt"
RUN_PREFIX = "forecast-v2-"
ADDITIONAL_VERSIONS = (44, 45, 46)
MOCK_OTP = False
BASE = v1.BASE
MANAGER, BUYER, DEMO_ADMIN = v1.MANAGER, v1.BUYER, v1.DEMO_ADMIN
restore_disposable = v1.restore_disposable
check_legacy_login = v1.check_legacy_login
ai_process = []


def start_services(run, env, support):
    ai.AI_PORT = 18094
    ai.AI = "http://127.0.0.1:18094"
    ai_process[:] = ai.start_services(run, env, support)
    return ai_process


def add_fixtures(sql, password, product):
    sql((priority.ROOT / "verification/academic_priority/forecast_v2_fixtures.sql").read_text(encoding="utf8"))
    assert sql("SELECT count(*) FROM products WHERE sku LIKE 'FX2-%'") == "6"
    sql(f"""UPDATE users SET password_hash=crypt('{password}',gen_salt('bf'))
            WHERE email IN ('{MANAGER}','{BUYER}','{DEMO_ADMIN}')""")
    return password


def populate_preview(sql, password, run):
    (run / "preview-login.txt").write_text(f"Email: {MANAGER}\nPassword: {password}\n", encoding="utf8")


def preview_instructions(run):
    print(f"Open {priority.UI}/login. Disposable credentials: {run / 'preview-login.txt'}. Ctrl+C stops this preview.",
          flush=True)


def check_browser(run, env, sql, support, manager, admin, cases, outage):
    chrome = priority.launch(run, "chrome", [
        str(support.CHROME_EXE), "--headless=new", "--disable-gpu", "--no-sandbox",
        "--disable-background-networking", "--no-first-run", "--remote-debugging-address=127.0.0.1",
        f"--remote-debugging-port={priority.CHROME_PORT}", f"--user-data-dir={run / 'chrome'}", "about:blank"
    ], env)
    browser = None
    try:
        support.wait_http(support.CHROME + "/json/list", chrome, "Chrome")
        browser = support.Browser()
        browser.go("/login")
        browser.actor(manager, "/demand-planning")
        for screen, width, height in (("desktop", 1440, 1000), ("mobile", 390, 844)):
            browser.call("Emulation.setDeviceMetricsOverride", width=width, height=height, deviceScaleFactor=1,
                         mobile=screen == "mobile")
            if screen == "mobile":
                browser.js("document.querySelector('.sidebar-open .mobile-close')?.click()")
                browser.expect("document.querySelector('.sidebar').getBoundingClientRect().right <= 1", "Closed menu")
            for label, case in cases.items():
                for key, name in (("productId", "productId"), ("warehouseId", "warehouseId"), ("from", "from"),
                                  ("horizon", "horizon"), ("frequency", "frequency")):
                    browser.field(f"[name={name}]", str(case[key]), ".forecast-config")
                browser.js("if (!document.querySelector('.forecast-assumptions').open) document.querySelector('.forecast-assumptions summary').click()")
                browser.field("[name=leadTimeDays]", "3", ".forecast-config")
                browser.field("[name=serviceLevel]", "90", ".forecast-config")
                browser.field("[name=orderingCost]", "100", ".forecast-config")
                browser.field("[name=holdingCost]", "2", ".forecast-config")
                browser.js("document.querySelector('.forecast-assumptions summary').click()")
                browser.button("Generate forecast", ".forecast-config")
                browser.expect(browser.has("Expected issues", "[role=tabpanel]"), "Forecast ready")
                for view, title, proof in (("overview", "Forecast Overview", "Demand history and forecast"),
                                         ("models", "Model Analysis", "Model comparison"),
                                         ("inventory", "Inventory Planning", "Confirmed demand and authorized supply"),
                                         ("quality", "Data Quality", "Historical coverage")):
                    browser.button(title, ".forecast-tabs")
                    browser.expect(browser.has(proof, "[role=tabpanel]"), f"Opened {title}")
                    if view == "overview":
                        browser.expect("!!document.querySelector('.forecast-chart svg.recharts-surface')", "Forecast chart")
                    if view == "inventory" and label == "rich":
                        browser.expect(browser.has("With", "[role=tabpanel]") + " || " + browser.has("893", "[role=tabpanel]"),
                                       "Inventory values are present")
                    if view == "quality":
                        browser.expect("document.querySelectorAll('.forecast-coverage-bar').length >= 2", "Coverage visualized")
                    browser.expect("document.documentElement.scrollWidth <= innerWidth + 1", "No page overflow")
                    browser.js("document.querySelector('.forecast-tabs').scrollIntoView({block:'start',behavior:'instant'})")
                    priority.shot(browser, run, f"{label}-{screen}-{view}")
        end = cases["rich"]["to"]
        browser.field("[name=from]", end, ".forecast-config")
        browser.expect("!document.querySelector('.forecast-results')", "Edits clear outdated results")
        browser.button("Generate forecast", ".forecast-config")
        browser.expect(browser.has("Insufficient data", "[role=tabpanel]"), "Insufficient state")
        outage()
        browser.button("Generate forecast", ".forecast-config")
        browser.expect(browser.has("Forecasting service unavailable", ".forecast-workspace"), "Forecast failure state")
        browser.go("/")
        browser.expect(browser.has("Business dashboard", ".page-content"), "ERP usable after Python outage")
        browser.actor(admin, "/demand-planning")
        browser.expect(browser.has("Your assigned roles do not grant access"), "Unauthorized route blocked")
    finally:
        if browser:
            browser.socket.close()
        if chrome.poll() is None:
            chrome.terminate()
            chrome.wait(timeout=15)


def smoke(run, env, sql, support, password, original):
    api = support.http.api

    def login(email):
        return api("POST", "/auth/login", body={"email": email, "password": password})[1]

    manager, buyer, admin = (login(email) for email in (MANAGER, BUYER, DEMO_ADMIN))
    token, buying_token, admin_token = (session["accessToken"] for session in (manager, buyer, admin))
    api("GET", BASE + "/options", expected=(401,))
    api("GET", BASE + "/options", admin_token, expected=(403,))
    options = api("GET", BASE + "/options", token)[1]
    cutoff = date.fromisoformat(options["latestHistoryDate"])
    site = sql("SELECT id FROM warehouses WHERE code='CAI'")
    other = sql("SELECT id FROM warehouses WHERE code='GZA'")
    products = {p["sku"]: p["id"] for p in options["products"]}

    def payload(sku, days, horizon=7, frequency="DAILY"):
        return {"productId": products[sku], "warehouseId": site, "from": str(cutoff-timedelta(days=days-1)),
                "to": str(cutoff), "horizon": horizon, "frequency": frequency, "leadTimeDays": 3, "serviceLevel": 90}

    sparse = payload("DM-0008", 90)
    rich = payload("FX2-STABLE", 420, 30) | {"orderingCost": 100, "holdingCost": 2}
    sql(f"""INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
            SELECT '{site}',b.id,'MEMBER',m.id,'V2 disposable scope check'
            FROM users b CROSS JOIN users m WHERE b.email='{BUYER}' AND m.email='{MANAGER}' ON CONFLICT DO NOTHING""")
    prior = v1.fingerprint(sql)
    assert [w["id"] for w in api("GET", BASE + "/options", buying_token)[1]["warehouses"]] == [site]
    api("POST", BASE, buying_token, sparse | {"warehouseId": other}, expected=(404,))
    api("POST", BASE, buying_token, sparse | {"from": "1900-01-01"}, expected=(400,))
    responses = {name: api("POST", BASE, token, case)[1] for name, case in {
        "sparse": sparse, "stable": rich, "growth": payload("FX2-GROWTH", 420, 30),
        "season": payload("FX2-SEASON", 420, 90), "intermittent": payload("FX2-SBA", 420, 30),
        "depleted": payload("FX2-DEPLETED", 420), "missing": payload("FX2-MISSING", 420, 30, "WEEKLY")
    }.items()}
    assert responses["sparse"] == api("POST", BASE, buying_token, sparse)[1]
    assert responses["sparse"]["result"]["confidence"] == "LIMITED"
    stable = responses["stable"]
    assert stable["result"]["confidence"] == "EVALUATED" and stable["result"]["holdout"]
    assert stable["inventory"]["available"] == 893 and stable["eoq"]
    assert stable["commitments"] == {"openDemand": 7, "reservedForOpenDemand": 7, "unreservedDemand": 0,
                                     "authorizedIncoming": 60, "datedThroughHorizon": 60}
    assert 0 < stable["result"]["inventoryPlan"]["remainingAfterHorizon"] < 893
    assert responses["depleted"]["quality"]["depletionDays"] >= 7
    assert responses["depleted"]["inventory"]["available"] == 0
    assert responses["depleted"]["result"]["inventoryPlan"]["stockCoverageDays"] == 0
    assert responses["depleted"]["result"]["inventoryPlan"]["reorderNow"] is None
    assert responses["missing"]["quality"]["missingDays"] == 54
    assert any(day["zeroIssues"] for day in responses["intermittent"]["coverage"])
    assert any(m["name"] == "Croston SBA" for m in responses["intermittent"]["result"]["models"])
    assert responses["season"]["result"]["selectedModel"] == "Seasonal naive"
    assert sum(p["days"] for p in responses["missing"]["result"]["forecast"]) == 30
    assert responses["missing"]["result"]["inventoryPlan"]["shortage"] > 0
    assert responses["stable"] == api("POST", BASE, token, rich)[1]

    def outage():
        ai_process[0].terminate()
        ai_process[0].wait(timeout=15)
        api("POST", BASE, token, rich, expected=(503,))
        api("GET", "/api/v1/analytics/dashboard", token)

    report = run / "forecast-v2-results.json"
    report.write_text(json.dumps(responses, indent=2), encoding="utf8")
    check_browser(run, env, sql, support, manager, admin, {"sparse": sparse, "rich": rich}, outage)
    assert v1.fingerprint(sql) == prior
    report.write_text(json.dumps({"cases": responses, "verified": {"unchangedErp": True,
        "auth": {"anonymous": 401, "admin": 403, "otherSite": 404, "assigned": 200},
        "outage": {"forecast": 503, "dashboard": 200}, "chromeScreenshots": 16}}, indent=2), encoding="utf8")
    print("PASS Forecast V2 sparse and synthetic ERP cases, permissions, snapshots, outage and 16 Chrome captures.", flush=True)


if __name__ == "__main__":
    assert "--fresh" in sys.argv and "--regression" not in sys.argv
    priority.DB_PORT, priority.API_PORT, priority.UI_PORT, priority.CHROME_PORT = 55494, 18894, 15894, 19894
    priority.API, priority.UI = "http://127.0.0.1:18894", "http://127.0.0.1:15894"
    for port in (priority.DB_PORT, priority.API_PORT, priority.UI_PORT, priority.CHROME_PORT, 18094):
        with socket.socket() as listener:
            listener.bind(("127.0.0.1", port))
    priority.main(sys.modules[__name__])
