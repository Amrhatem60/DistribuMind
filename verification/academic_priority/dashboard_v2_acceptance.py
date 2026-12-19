"""Restore, verify and preview Dashboard V2 on its isolated loopback services."""
from datetime import date, timedelta
from uuid import uuid4
import json
import shutil
import socket
import subprocess
import sys

import ai_acceptance as ai
import assistant_v2_acceptance as assistant
import forecast_acceptance as forecast
import forecast_v2_acceptance as forecasting
import or_workspace as priority
import final_release

RUN_PREFIX = "dashboard-v2-"
BUILD_POINTER = "dashboard-v2-build.txt"
ADDITIONAL_VERSIONS = (44, 45, 46)
MOCK_OTP = False
BASE = "/api/v1/analytics/management"
restore_disposable = forecasting.restore_disposable
check_legacy_login = forecasting.check_legacy_login
populate_preview = forecasting.populate_preview
preview_instructions = forecasting.preview_instructions
configure_environment = assistant.configure_environment
ai_process = []


def start_services(run, env, support):
    ai.AI_PORT = 18097
    ai.AI = "http://127.0.0.1:18097"
    ai_process[:] = ai.start_services(run, env, support)
    return ai_process


def add_fixtures(sql, password, product):
    forecasting.add_fixtures(sql,password,product)
    # Partial valuation fixture is isolated, and preserves the already recorded subtotal.
    sql("""UPDATE stock_balances SET valuation_state='INCOMPLETE'
           WHERE product_id=(SELECT id FROM products WHERE sku='FX2-MISSING')
             AND quantity>0 AND valuation_state='KNOWN'""")
    return password


def regression(run, env, build, data, pg_bin, password):
    local = priority.ARTIFACTS / "forecast-build-v1/maven-cache"
    settings = {key:value for key,value in env.items() if not key.startswith(("AI_", "DB_", "SPRING_"))}
    settings.update(E_TEST_PGDATA=str(data), E_TEST_DB_PORT="55497", E_TEST_DB_PASSWORD=password,
                    E_TEST_PG_CLIENT_BIN=str(pg_bin), TEMP=str(run), TMP=str(run))
    names = ("ManagementForecastTest,AssistantPostgresIntegrationTest,AssistantQuestionTest,AiServiceClientTest,ForecastServiceTest,"
             "BusinessSimulationTest,ReceivableAgingTest,FinancialModelsTest,"
             "SalesWorkflowPostgresIntegrationTest#confirmsWithAuditedOverridesAndIssuesPartialStockExactlyOnce")
    with (run / "java-regression.log").open("wb") as log:
        command = [shutil.which("mvn.cmd"), "-o", f"-Dmaven.repo.local={local}", "-q", f"-Dtest={names}", "test"]
        result = subprocess.run(command, cwd=build / "backend", env=settings, stdout=log, stderr=subprocess.STDOUT,
                                timeout=210, creationflags=priority.WINDOW)
    assert result.returncode == 0, run / "java-regression.log"


def browser_checks(run, env, support, accounts, site, stable, sparse):
    chrome = priority.launch(run,"chrome",[str(support.CHROME_EXE),"--headless=new","--disable-gpu","--no-sandbox",
        "--disable-background-networking","--no-first-run","--remote-debugging-address=127.0.0.1",
        f"--remote-debugging-port={priority.CHROME_PORT}",f"--user-data-dir={run/'chrome'}","about:blank"],env)
    browser=None
    try:
        support.wait_http(support.CHROME+"/json/list",chrome,"Chrome")
        browser=support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride",width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go("/login")
        browser.actor(accounts["manager"],"/dashboard")
        browser.expect(browser.has("Net invoiced sales",".exec-summary"),"Executive metrics")
        browser.expect("!!document.querySelector('.exec-chart svg.recharts-surface')","Sales chart")
        browser.expect(browser.has("Manager scenario fixture",".exec-scenario"),"Owned hypothetical scenario")
        priority.shot(browser,run,"manager-overview-desktop")
        browser.js("document.querySelector('.exec-chart').closest('section').scrollIntoView({block:'start'})")
        priority.shot(browser,run,"manager-financial-desktop")
        browser.js("document.querySelector('#prediction').scrollIntoView({block:'start'})")
        browser.button("Choose forecast products","#prediction")
        browser.field("label:nth-child(1) select",site,".exec-forecast-filters")
        browser.field("label:nth-child(2) select",stable,".exec-forecast-filters")
        browser.field("label:nth-child(3) select",sparse,".exec-forecast-filters")
        browser.button("Refresh outlook","#prediction")
        browser.expect(browser.has("2 of 2 selected","#prediction"),"Forecast batch coverage")
        browser.expect(browser.has("limited","#prediction"),"Limited forecast warning")
        browser.js("document.querySelector('#prediction').scrollIntoView({block:'start'})")
        priority.shot(browser,run,"manager-outlook-desktop")
        browser.js(f"document.querySelector('#prediction a[href*={json.dumps('productId='+stable)}]').click()")
        browser.expect(f"document.querySelector('select[name=productId]')?.value === {json.dumps(stable)} && "
                       f"document.querySelector('select[name=warehouseId]')?.value === {json.dumps(site)}","Forecast drilldown prefill")
        browser.go("/dashboard")
        browser.field("[name=warehouseId]",site,".exec-filters")
        browser.button("Apply filters",".exec-filters")
        browser.expect(browser.has("Cairo Distribution",".exec-summary-title"),"Scoped summary")
        browser.expect("!document.querySelector('.exec-scenario')","Scenario withheld under a different scope")
        browser.js("""document.querySelector('a[href*="view=receivables"]').click()""")
        browser.expect(f"document.querySelector('select[name=warehouse]')?.value === {json.dumps(site)}","Financial drilldown scope")
        browser.expect(browser.has("Receivables & cash",".bi-tabs"),"Financial tab")
        browser.go("/dashboard")
        browser.expect(browser.has("Net invoiced sales",".exec-summary"),"Refreshed management home")
        browser.js("""document.querySelector('a[href="/assistant"][class="exec-link"]').click()""")
        browser.expect("document.querySelector('#assistant-question')?.value.includes('net invoiced sales')","Assistant contextual draft")
        for role in ("super","finance","purchasing","sales","warehouse","admin"):
            browser.actor(accounts[role],"/dashboard")
            browser.expect("!!document.querySelector('.exec-summary')",role+" dashboard")
            if role in ("super","finance"):
                browser.expect(browser.has("Net invoiced sales",".exec-summary"),role+" financial entitlement")
                browser.expect("!document.querySelector('#prediction') && !document.querySelector('.exec-scenario')","Manager-only data")
            else:
                browser.expect("!document.querySelector('.exec-chart') && !document.body.innerText.includes('Outstanding receivables')",role+" restricted finance")
            if role=="warehouse":
                browser.expect(browser.has("Open sales orders",".exec-dashboard"),"Warehouse scoped operations")
                priority.shot(browser,run,"warehouse-desktop")
            if role=="purchasing":
                browser.expect("!!document.querySelector('#prediction')","Purchasing forecast access")
        browser.actor(accounts["manager"],"/dashboard")
        browser.expect(browser.has("Net invoiced sales",".exec-summary"),"Manager summary")
        browser.call("Emulation.setDeviceMetricsOverride",width=390,height=844,deviceScaleFactor=1,mobile=True)
        browser.js("document.querySelector('.sidebar-open .mobile-close')?.click()")
        browser.expect("document.querySelector('.sidebar').getBoundingClientRect().right <= 1","Mobile sidebar closed")
        browser.expect("document.documentElement.scrollWidth <= innerWidth+1","Mobile width")
        priority.shot(browser,run,"manager-mobile")
    finally:
        if browser: browser.socket.close()
        if chrome.poll() is None:
            chrome.terminate()
            chrome.wait(timeout=15)


def smoke(run, env, sql, support, password, original):
    api=support.http.api
    def login(email):
        return api("POST","/auth/login",body={"email":email,"password":password})[1]
    accounts={"manager":login(forecasting.MANAGER),"admin":login(forecasting.DEMO_ADMIN),
              "purchasing":login(forecasting.BUYER)}
    ids={}
    for label,role in (("super","SUPER_ADMIN"),("finance","FINANCE"),("warehouse","WAREHOUSE"),
                       ("sales","SALES_REP"),("other","MANAGER"),("driver","DELIVERY")):
        ids[label],accounts[label]=final_release.account(sql,api,password,"dashboard-"+label,role)
    ids["purchasing"]=accounts["purchasing"]["user"]["id"]
    site=sql("SELECT id FROM warehouses WHERE code='CAI'")
    other_site=sql("SELECT id FROM warehouses WHERE code='GZA'")
    actor=accounts["manager"]["user"]["id"]
    for role in ("purchasing","warehouse"):
        sql(f"""INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
            VALUES ('{site}','{ids[role]}','MEMBER','{actor}','Dashboard isolated scope fixture') ON CONFLICT DO NOTHING""")
    customer=sql("SELECT customer_id FROM sales_orders WHERE warehouse_id='"+site+"' AND status IN ('CONFIRMED','PARTIALLY_FULFILLED') ORDER BY id LIMIT 1")
    assert customer
    sql(f"UPDATE customers SET sales_rep_id='{ids['sales']}' WHERE id='{customer}'")
    tokens={role:session["accessToken"] for role,session in accounts.items()}
    manager=tokens["manager"]
    prior=forecast.fingerprint(sql)
    period="from=2026-12-01&to=2026-12-14"
    def report(role, scope=None, expected=(200,)):
        return api("GET",BASE+"?"+period+("&warehouseId="+scope if scope else ""),tokens.get(role),expected=expected)[1]
    report("anonymous",expected=(401,))
    report("driver",expected=(403,))
    fixture={"mode":"SALES","origin":{"source":"MANUAL"},"baseline":{"quantity":1000,"price":100,"unitCost":70},
             "alternatives":[{"name":"Reduced price","values":{"price":90,"quantity":1300}}],
             "objective":{"metric":"Gross contribution","direction":"MAXIMIZE"}}
    api("POST","/api/v1/scenarios/simulation/save",manager,{"name":"Manager scenario fixture","request":fixture},expected=(201,))
    results={}
    dashboard=report("manager")
    scoped=report("manager",site)
    historic=api("GET",BASE+"?from=2026-11-01&to=2026-11-14",manager)[1]
    assert historic["receivables"]["outstanding"]==dashboard["receivables"]["outstanding"]
    assert historic["stock"]==dashboard["stock"] and historic["openSalesOrders"]==dashboard["openSalesOrders"]
    assert historic["procurement"]["authority"]==dashboard["procurement"]["authority"]
    assert historic["delivery"]["pending"]==dashboard["delivery"]["pending"]
    for actual,scope in ((dashboard,None),(scoped,site)):
        reference=api("GET","/api/v1/analytics/intelligence?"+period+("&warehouse="+scope if scope else ""),manager)[1]
        sales=actual["sales"]
        assert sales["net"]==reference["sales"]["current"]["net"]
        assert sales["contribution"]==reference["sales"]["current"]["contribution"]
        assert sales["growth"]==reference["sales"]["growth"]
        assert sales["margin"]==reference["sales"]["current"]["margin"]
        assert sales["trend"]==reference["sales"]["daily"]
        assert actual["receivables"]["aging"]==reference["receivables"]["aging"]
        assert actual["receivables"]["outstanding"]==reference["receivables"]["outstanding"]
        assert actual["stock"]["knownValue"]==reference["inventory"]["valuation"]["known_value"]
        assert actual["stock"]["missingValue"]==reference["inventory"]["valuation"]["missing_value"]
        if scope:
            assert actual["receivables"]["received"] is None
        else:
            assert actual["receivables"]["allocated"]==reference["cash"]["allocated"]
    assert dashboard["stock"]["missingValue"]>0
    attention={row["title"]:row for row in dashboard["attention"]}
    assert attention["Investigate unknown stock costs"]["value"]==dashboard["stock"]["missingValue"]
    assert attention["Investigate overdue receivables"]["value"]==dashboard["receivables"]["overdue"]
    assert dashboard["scenarios"][0]["name"]=="Manager scenario fixture" and dashboard["scenarios"][0]["alternative"]==26000
    assert scoped["scenarios"] is None
    for row in dashboard["salesCommitments"]:
        assert row["remaining"]==row["ordered"]-row["fulfilled"]
    assert not any(item["name"]=="Manager scenario fixture" for item in report("other")["scenarios"])
    conversation=api("POST","/api/v1/assistant/conversations",manager,expected=(201,))[1]["id"]
    answer=api("POST",f"/api/v1/assistant/conversations/{conversation}/messages",manager,
        {"text":scoped["assistantQuestion"],"requestId":str(uuid4())})[1]
    assert answer["error"] is None
    result=answer["history"]["messages"][-1]
    assert next(row["value"] for row in result["metrics"] if row["name"]=="Net invoiced sales")==scoped["sales"]["net"]
    results["assistantParity"]=result
    for role in ("super","finance"):
        actual=report(role)
        assert actual["sales"]==dashboard["sales"] and actual["receivables"]==dashboard["receivables"]
        assert actual["scenarios"] is None and not actual["forecast"]
        results[role]=actual
    for role in ("purchasing","sales","warehouse","admin"):
        actual=report(role)
        assert actual["sales"] is None and actual["receivables"] is None and actual["scenarios"] is None
        assert not actual["stock"] or actual["stock"]["knownValue"] is None
        assert not any(row["unit"]=="EGP" for row in actual["attention"])
        if role in ("purchasing","warehouse"):
            assert [row["id"] for row in actual["sites"]]==[site]
            assert actual["stock"]["health"]==scoped["stock"]["health"]
            report(role,other_site,expected=(404,))
        if role=="sales":
            owned=int(sql(f"SELECT count(*) FROM sales_orders o JOIN customers c ON c.id=o.customer_id WHERE c.sales_rep_id='{ids['sales']}' AND o.status IN ('CONFIRMED','PARTIALLY_FULFILLED')"))
            assert actual["openSalesOrders"]==owned and actual["stock"] is None and actual["delivery"] is None
        results[role]=actual
    options=api("GET","/api/v1/inventory/forecast/options",manager)[1]
    products={row["sku"]:row["id"] for row in options["products"]}
    stable,sparse=products["FX2-STABLE"],products["DM-0008"]
    body={"warehouseId":site,"productIds":[stable,sparse]}
    batch=api("POST",BASE+"/forecast",manager,body)[1]
    assert batch["requested"]==batch["evaluated"]==2
    for row in batch["rows"]:
        direct=api("POST","/api/v1/inventory/forecast",manager,{"productId":row["productId"],"warehouseId":site,
            "from":batch["historyFrom"],"to":batch["historyTo"],"frequency":"DAILY","horizon":30})[1]
        assert row["demand"]==direct["result"]["total"] and row["confidence"]==direct["result"]["confidence"]
        assert row["replenishment"]==direct["result"]["inventoryPlan"]["replenishment"]
    assert batch["rows"][1]["confidence"]=="LIMITED"
    api("POST",BASE+"/forecast",tokens["purchasing"],body)
    api("POST",BASE+"/forecast",tokens["purchasing"],body|{"warehouseId":other_site},expected=(404,))
    api("POST",BASE+"/forecast",tokens["finance"],body,expected=(403,))
    api("POST",BASE+"/forecast",manager,body|{"productIds":[stable,sparse,stable,sparse]},expected=(400,))
    results.update(manager=dashboard,managerScoped=scoped,forecast=batch)
    (run/"dashboard-v2-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf8")
    browser_checks(run,env,support,accounts,site,stable,sparse)
    ai_process[0].terminate()
    ai_process[0].wait(timeout=15)
    unavailable=api("POST",BASE+"/forecast",manager,body)[1]
    assert unavailable["evaluated"]==0 and all(row["status"]=="SERVICE_UNAVAILABLE" and row["demand"] is None for row in unavailable["rows"])
    assert report("manager")["sales"]==dashboard["sales"]
    results["forecastUnavailable"]=unavailable
    assert forecast.fingerprint(sql)==prior
    (run/"dashboard-v2-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf8")
    print("PASS Dashboard V2 canonical parity, scoped roles, recommendation rules, forecast fallback, ownership, Chrome and ERP fingerprints.",flush=True)


if __name__=="__main__":
    assert "--fresh" in sys.argv
    priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55497,18897,15897,19897
    priority.API,priority.UI="http://127.0.0.1:18897","http://127.0.0.1:15897"
    with socket.socket() as listener: listener.bind(("127.0.0.1",18097))
    try: priority.main(sys.modules[__name__])
    except KeyboardInterrupt: pass
