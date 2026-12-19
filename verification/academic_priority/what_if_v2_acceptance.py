"""Verify or preview What-If V2 against a new guarded academic restore."""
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

RUN_PREFIX = "what-if-v2-"
BUILD_POINTER = "what-if-v2-build.txt"
ADDITIONAL_VERSIONS = (44, 45, 46)
MOCK_OTP = False
BASE = "/api/v1/scenarios"
SIMULATION = BASE + "/simulation"
ASSISTANT = "/api/v1/assistant/conversations"
restore_disposable = forecasting.restore_disposable
check_legacy_login = forecasting.check_legacy_login
add_fixtures = forecasting.add_fixtures
populate_preview = forecasting.populate_preview
preview_instructions = forecasting.preview_instructions
configure_environment = assistant.configure_environment


def start_services(run, env, support):
    ai.AI_PORT = 18096
    ai.AI = "http://127.0.0.1:18096"
    return ai.start_services(run, env, support)


def regression(run, env, build, data, pg_bin, password):
    local = priority.ARTIFACTS / "forecast-build-v1/maven-cache"
    settings = {key:value for key,value in env.items() if not key.startswith(("AI_", "DB_", "SPRING_"))}
    settings.update(E_TEST_PGDATA=str(data), E_TEST_DB_PORT="55496", E_TEST_DB_PASSWORD=password,
                    E_TEST_PG_CLIENT_BIN=str(pg_bin), TEMP=str(run), TMP=str(run))
    names = ("BusinessSimulationTest,AssistantPostgresIntegrationTest,AssistantQuestionTest,AiServiceClientTest,"
             "ForecastServiceTest,OptimizationServiceTest,FinancialModelsTest")
    with (run / "java-regression.log").open("wb") as log:
        command = [shutil.which("mvn.cmd"), "-o", f"-Dmaven.repo.local={local}", "-q", f"-Dtest={names}", "test"]
        result = subprocess.run(command, cwd=build / "backend", env=settings, stdout=log, stderr=subprocess.STDOUT,
                                timeout=210, creationflags=priority.WINDOW)
    assert result.returncode == 0, run / "java-regression.log"


def browser_checks(run, env, support, manager, admin):
    chrome = priority.launch(run,"chrome",[str(support.CHROME_EXE),"--headless=new","--disable-gpu","--no-sandbox",
        "--disable-background-networking","--no-first-run","--remote-debugging-address=127.0.0.1",
        f"--remote-debugging-port={priority.CHROME_PORT}",f"--user-data-dir={run/'chrome'}","about:blank"],env)
    browser=None
    try:
        support.wait_http(support.CHROME+"/json/list",chrome,"Chrome")
        browser=support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride",width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go("/login")
        browser.actor(manager,"/what-if")
        results = ".sim-results"
        browser.expect(browser.has("Scenario setup",".sim-configuration"),"Manager scenario setup")
        for field,value in {"quantity":"1000","price":"100","unitCost":"70","variableCost":"0","fixedCost":"10000"}.items():
            browser.field(f"input[name='{field}']",value,".sim-card:first-of-type")
        for field,value in {"quantity":"1300","price":"90"}.items():
            browser.field(f"input[name='{field}']",value,".sim-configuration > .sim-card:nth-of-type(2)")
        browser.js("document.querySelector('.sim-configuration > details').open = true")
        browser.field(".sim-field-pair:nth-child(2) select","price",".sim-configuration > details")
        browser.field(".sim-field-pair:nth-child(2) input","80,90,100",".sim-configuration > details")
        browser.field(".sim-field-pair:nth-child(3) select","quantity",".sim-configuration > details")
        browser.field(".sim-field-pair:nth-child(3) input","1000,1300,1500",".sim-configuration > details")
        browser.button("Compare scenarios",".sim-actions")
        browser.expect(browser.has("26,000",results),"Calculated reference contribution")
        browser.expect(browser.has("Sensitivity results",".sim-workspace"),"Two-variable sensitivity")
        browser.expect("!!document.querySelector('.sim-chart svg.recharts-surface')","Comparison chart")
        browser.js("document.querySelector('.sim-results').scrollIntoView({block:'start'})")
        priority.shot(browser,run,"desktop-sales-comparison")
        browser.js("document.querySelector('.sim-best').closest('section').scrollIntoView({block:'end'})")
        priority.shot(browser,run,"desktop-sensitivity")
        browser.field("input[name='price']","91",".sim-configuration > .sim-card:nth-of-type(2)")
        browser.expect("!document.querySelector('.sim-results') && document.body.innerText.includes('Assumptions changed')","Stale results hidden")
        browser.field(".sim-actions input","Browser comparison",".sim-workspace")
        browser.button("Save comparison",".sim-actions")
        browser.expect(browser.has("Browser comparison",results),"Save comparison")
        browser.button("Financial scenarios",".sim-tabs")
        browser.button("Browser comparison",".sim-saved")
        browser.expect(browser.has("27,300",results),"Reopen immutable comparison")
        browser.call("Emulation.setDeviceMetricsOverride",width=390,height=844,deviceScaleFactor=1,mobile=True)
        browser.js("document.querySelector('.sidebar-open .mobile-close')?.click()")
        browser.expect("document.querySelector('.sidebar').getBoundingClientRect().right <= 1","Mobile navigation closed")
        browser.expect("document.documentElement.scrollWidth <= innerWidth + 1","Mobile workspace fits")
        browser.js("document.querySelector('.sim-kpis').scrollIntoView({block:'start'})")
        priority.shot(browser,run,"mobile-sales-comparison")
        browser.call("Emulation.setDeviceMetricsOverride",width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.button("Inventory and procurement",".sim-tabs")
        browser.field(".sim-configuration section:first-of-type select:first-of-type","FORECAST",".sim-workspace")
        browser.expect("Array.from(document.querySelectorAll('.sim-configuration section:first-of-type select option')).some(o => o.text.includes('FX2-STABLE'))","Forecast product options")
        choice = browser.js("Array.from(document.querySelectorAll('select option')).find(o => o.text.includes('FX2-STABLE')).value")
        site = browser.js("Array.from(document.querySelectorAll('select option')).find(o => o.text.includes('Cairo Distribution')).value")
        browser.field(".sim-configuration section:first-of-type label:nth-child(2) select",choice,".sim-workspace")
        browser.field(".sim-configuration section:first-of-type label:nth-child(3) select",site,".sim-workspace")
        browser.field("input[name='demandChange']","20",".sim-configuration > .sim-card:nth-of-type(2)")
        browser.button("Compare scenarios",".sim-actions")
        browser.expect(browser.has("Forecast source",results),"Forecast-linked scenario in the browser")
        browser.expect(browser.has("354.8571",results),"Demand +20 percent")
        browser.js("document.querySelector('.sim-results').scrollIntoView({block:'start'})")
        priority.shot(browser,run,"desktop-forecast-scenario")
        browser.actor(admin,"/what-if")
        browser.expect("!document.querySelector('.sim-configuration') && !document.querySelector('.sim-results')","Admin comparison denial")
    finally:
        if browser:
            browser.socket.close()
        if chrome.poll() is None:
            chrome.terminate()
            chrome.wait(timeout=15)


def smoke(run, env, sql, support, password, original):
    api = support.http.api
    def login(email):
        return api("POST","/auth/login",body={"email":email,"password":password})[1]
    manager_login, admin_login, buyer_login = (login(email) for email in (forecasting.MANAGER,forecasting.DEMO_ADMIN,forecasting.BUYER))
    manager, admin, buyer = (session["accessToken"] for session in (manager_login,admin_login,buyer_login))
    prior = forecast.fingerprint(sql)
    base = {"mode":"SALES","origin":{"source":"MANUAL"},"baseline":{"quantity":1000,"price":100,"unitCost":70,
            "fixedCost":10000,"variableCost":0},"alternatives":[{"name":"Lower price","values":{"price":90,"quantity":1300}},
            {"name":"Hold price","values":{"quantity":1000}}],"objective":{"metric":"Gross contribution","direction":"MAXIMIZE"},
            "sensitivity":{"alternative":0,"x":{"field":"price","values":[90,100]},"y":{"field":"quantity","values":[1000,1300]}}}
    def compare(body):
        return api("POST",SIMULATION,manager,body)[1]
    def metric(result, key, variant=0):
        return next(row for row in result["alternatives"][variant]["metrics"] if row["name"]==key)
    def ask(text, token=manager):
        chat = api("POST",ASSISTANT,token,expected=(201,))[1]["id"]
        message = api("POST",f"{ASSISTANT}/{chat}/messages",token,{"text":text,"requestId":str(uuid4())})[1]
        assert message["error"] is None, message["error"]
        return message["history"]["messages"][-1]

    for token,status in ((None,401),(admin,403),(buyer,403)):
        api("POST",SIMULATION,token,base,expected=(status,))
    sales = compare(base)
    assert metric(sales,"Gross contribution")["proposedValue"]==26000
    assert metric(sales,"Quantity to preserve contribution")["proposedValue"]==1500
    assert sales["ranking"][0]["name"]=="Hold price" and sales["sensitivity"]["cells"][-1]["value"]==39000
    results = {"manualSales":sales}
    choices=api("GET","/api/v1/inventory/forecast/options",manager)[1]
    site=sql("SELECT id FROM warehouses WHERE code='CAI'")
    products={row["sku"]:row["id"] for row in choices["products"]}
    end=date.fromisoformat(choices["latestHistoryDate"])
    start=end-timedelta(days=89)
    origin={"productId":products["FX2-STABLE"],"warehouseId":site,"from":str(start),"to":str(end),"frequency":"DAILY","horizon":30}
    forecast_result=api("POST","/api/v1/inventory/forecast",manager,origin)[1]
    forecast_body={"mode":"INVENTORY","origin":{"source":"FORECAST",**origin},
        "baseline":{"price":20,"unitCost":5,"orderCost":100,"holdingCost":2,"purchaseQty":100,"leadDays":7},
        "alternatives":[{"name":"Demand grows","values":{"demandChange":20,"costChange":15,"leadDays":10}}],
        "objective":{"metric":"Coverage days","direction":"MAXIMIZE"}}
    inventory=compare(forecast_body)
    assert abs(metric(inventory,"Demand quantity")["baselineValue"]-forecast_result["result"]["total"])<0.0001
    assert abs(metric(inventory,"Demand quantity")["proposedValue"]-forecast_result["result"]["total"]*1.2)<0.0001
    assert inventory["evidence"]["confidence"]==forecast_result["result"]["confidence"]
    assert metric(inventory,"Purchase spend")["proposedValue"]==575
    assert metric(inventory,"EOQ order quantity")["proposedValue"]>0
    assert metric(inventory,"Available stock")["baselineValue"]==forecast_result["inventory"]["available"]
    forecast_body["origin"]["productId"]=products["DM-0008"]
    sparse=compare(forecast_body)
    assert sparse["evidence"]["confidence"]=="LIMITED"
    forecast_body["origin"]["warehouseId"]=str(uuid4())
    api("POST",SIMULATION,manager,forecast_body,expected=(404,))
    finance=compare({"mode":"FINANCE","origin":{"source":"MANUAL","from":"2025-01-01"},"baseline":{"amount":10000,"rate":25,"collectionDays":365},
        "alternatives":[{"name":"Collect today","values":{"discount":10,"collectionDays":0}}],
        "objective":{"metric":"Present value","direction":"MAXIMIZE"}})
    assert metric(finance,"Present value")["baselineValue"]==8000
    assert metric(finance,"Present value")["proposedValue"]==9000
    assert metric(finance,"Break-even early discount")["proposedValue"]==20
    results.update(inventory=inventory, sparse=sparse,finance=finance)

    period="2026-12-01/2026-12-14"
    legacy=api("POST",BASE,manager,{"name":"V1 price","scenarioType":"PRICE_CHANGE","baselinePeriod":period,
        "inputs":{"productId":products["DM-0008"],"newUnitPrice":20,"volumeChangePercent":-5}},expected=(201,))[1]
    legacy=api("POST",f"{BASE}/{legacy['id']}/run",manager)[1]
    recorded={"mode":"SALES","origin":{"source":"RECORDED_SALES","productId":products["DM-0008"],
        "from":"2026-12-01","to":"2026-12-14"},"baseline":{},
        "alternatives":[{"name":"Price test","values":{"price":20,"demandChange":-5}}],
        "objective":{"metric":"Gross contribution","direction":"MAXIMIZE"}}
    direct=compare(recorded)
    for old,new in (("Unit volume","Units sold"),("Invoiced revenue","Revenue"),("Gross profit","Gross contribution")):
        old_value=next(row for row in legacy["metrics"] if row["name"]==old)
        new_value=metric(direct,new)
        assert new_value["baselineValue"]==old_value["baselineValue"] and new_value["proposedValue"]==old_value["proposedValue"],(old_value,new_value)
    result=ask("How many additional units must be sold to preserve current contribution for product:DM-0008 new-price:20 volume-change:-5 2026-12-01 2026-12-14?")
    assert next(row["value"] for row in result["metrics"] if row["name"]=="Quantity to preserve contribution")==metric(direct,"Quantity to preserve contribution")["proposedValue"]
    demand=ask("How would a 20% demand increase affect stock coverage product:FX2-STABLE warehouse:CAI?")
    assert next(row["value"] for row in demand["metrics"] if row["name"]=="Coverage days")==metric(inventory,"Coverage days")["proposedValue"]
    pct=ask("What happens if the selling price decreases by 10% product:DM-0008 2026-12-01 2026-12-14?")
    recorded["alternatives"][0]["values"]={"priceChange":-10}
    assert next(row["value"] for row in pct["metrics"] if row["name"]=="Revenue")==metric(compare(recorded),"Revenue")["proposedValue"]
    supplier=ask("What happens if supplier costs increase by 15% product:FX2-STABLE warehouse:CAI purchase-qty:100 baseline-unit-cost:5?")
    assert next(row["value"] for row in supplier["metrics"] if row["name"]=="Purchase spend")==575
    saved=api("POST",f"{SIMULATION}/save",manager,{"name":"Reference comparison","request":base},expected=(201,))[1]
    assert api("GET",f"{BASE}/{saved['id']}",manager)[1]["baselineSnapshot"]==sales
    latest=ask("Which of these scenarios has the highest contribution?")
    assert "Alternative: Hold price" in latest["analysis"]["notes"]
    assert next(row["value"] for row in latest["metrics"] if row["name"]=="Gross contribution")==30000
    buyer_id=buyer_login["user"]["id"]
    sql(f"INSERT INTO user_roles(user_id,role_id) SELECT '{buyer_id}',id FROM roles WHERE name='MANAGER' ON CONFLICT DO NOTHING")
    other=login(forecasting.BUYER)["accessToken"]
    assert saved["id"] not in [row["id"] for row in api("GET",BASE,other)[1]]
    for scenario in (saved, legacy):
        for suffix,method in (("","GET"),("/run","POST"),("/explain","POST")):
            api(method,f"{BASE}/{scenario['id']}{suffix}",other,expected=(404,))
    sql(f"DELETE FROM user_roles WHERE user_id='{buyer_id}' AND role_id=(SELECT id FROM roles WHERE name='MANAGER')")
    results.update(recordedSales=direct,assistantPrice=result,assistantPricePercent=pct,assistantDemand=demand,
                   assistantSupplier=supplier,assistantRanking=latest)
    assert forecast.fingerprint(sql)==prior
    (run/"what-if-v2-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf8")
    browser_checks(run,env,support,manager_login,admin_login)
    assert forecast.fingerprint(sql)==prior
    print("PASS What-If V2 API, independently calculated references, source parity, ownership, unchanged ERP fingerprint and Chrome.",flush=True)


if __name__=="__main__":
    assert "--fresh" in sys.argv
    priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55496,18896,15896,19896
    priority.API,priority.UI="http://127.0.0.1:18896","http://127.0.0.1:15896"
    with socket.socket() as listener:
        listener.bind(("127.0.0.1",18096))
    try:
        priority.main(sys.modules[__name__])
    except KeyboardInterrupt:
        pass
