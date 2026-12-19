"""Guarded advanced procurement / inventory acceptance."""
from datetime import date,timedelta
from uuid import uuid4
import json
import shutil
import socket
import subprocess
import sys
import ai_acceptance as ai
import decision_v2_acceptance as previous
import forecast_acceptance as forecast
import forecast_v2_acceptance as forecasting
import or_workspace as priority

RUN_PREFIX="apv1-"
BUILD_POINTER="ap-build.txt"
ADDITIONAL_VERSIONS=(44,45,46)
MOCK_OTP=False
restore_disposable=previous.restore_disposable
check_legacy_login=previous.check_legacy_login
add_fixtures=previous.add_fixtures
populate_preview=previous.populate_preview
preview_instructions=previous.preview_instructions
configure_environment=previous.configure_environment
BASE="/api/v1/optimization/procurement"
ai_process=[]

def start_services(run,env,support):
    ai.AI_PORT=18100
    ai.AI="http://127.0.0.1:18100"
    ai_process[:]=ai.start_services(run,env,support)
    return ai_process

def regression(run,env,build,data,pg_bin,password):
    settings={key:value for key,value in env.items() if not key.startswith(("AI_","DB_","SPRING_"))}
    settings.update(E_TEST_PGDATA=str(data),E_TEST_DB_PORT="55500",E_TEST_DB_PASSWORD=password,
                    E_TEST_PG_CLIENT_BIN=str(pg_bin),TEMP=str(run),TMP=str(run))
    tests=("AdvancedProcurementTest,OptimizationServiceTest,AssistantPostgresIntegrationTest,AssistantQuestionTest,"
           "ForecastServiceTest,ManagementForecastTest,BusinessSimulationTest,FinancialModelsTest,"
           "SalesWorkflowPostgresIntegrationTest#confirmsWithAuditedOverridesAndIssuesPartialStockExactlyOnce")
    with (run/"java-regression.log").open("wb") as log:
        result=subprocess.run([shutil.which("mvn.cmd"),"-o",f"-Dmaven.repo.local={priority.ARTIFACTS/'forecast-build-v1/maven-cache'}",
            "-q",f"-Dtest={tests}","test"],cwd=build/"backend",env=settings,stdout=log,stderr=subprocess.STDOUT,
            timeout=210,creationflags=priority.WINDOW)
    assert result.returncode==0,run/"java-regression.log"

def browser_checks(run,env,support,manager,buyer,admin,product,site):
    chrome=priority.launch(run,"chrome",[str(support.CHROME_EXE),"--headless=new","--disable-gpu","--no-sandbox",
        "--disable-background-networking","--no-first-run","--remote-debugging-address=127.0.0.1",
        f"--remote-debugging-port={priority.CHROME_PORT}",f"--user-data-dir={run/'chrome'}","about:blank"],env)
    browser=None
    try:
        support.wait_http(support.CHROME+"/json/list",chrome,"Chrome")
        browser=support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride",width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go("/login")
        browser.actor(manager,"/operations-research?procurement=eoq")
        browser.expect(browser.has("Advanced procurement","h1"),"Advanced workspace")
        for label,proof,name in (("Optimize purchase quantity","Verified advisory result","eoq"),
                                 ("Choose suppliers / allocate budget","4,600","suppliers"),
                                 ("Plan future replenishment","Purchasing schedule","periods"),
                                 ("Redistribute warehouse stock","Suggested transfers","rebalance")):
            browser.button(label,".decision-objectives")
            browser.button("Load synthetic reference",".ap-form")
            browser.button("Calculate verified plan",".ap-form")
            browser.expect(browser.has(proof,".ap-results"),name+" verified")
            browser.expect(browser.has("OPTIMAL",".ap-results"),"Optimal "+name)
            if name in ("eoq","rebalance"):
                browser.expect("!!document.querySelector('[aria-label=\"Baseline and optimized comparison\"] progress')","Baseline comparison chart")
            browser.js("document.querySelector('.ap-results').scrollIntoView({block:'start'})")
            priority.shot(browser,run,"advanced-"+name)
        browser.call("Emulation.setDeviceMetricsOverride",width=390,height=844,deviceScaleFactor=1,mobile=True)
        browser.js("document.querySelector('.sidebar-open .mobile-close')?.click()")
        browser.expect("document.querySelector('.sidebar').getBoundingClientRect().right<=1","Navigation closed")
        browser.expect("document.documentElement.scrollWidth<=innerWidth+1","Responsive width")
        priority.shot(browser,run,"advanced-mobile")
        browser.call("Emulation.setDeviceMetricsOverride",width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go("/operations-research?procurement=eoq&forecast=true&productId="+product+"&warehouseId="+site)
        browser.button("Load synthetic reference",".ap-form")
        browser.field("label:has(select[name=discount]) select","ALL_UNITS",".ap-form")
        browser.field(".ap-context label:nth-of-type(3) select","FORECAST",".ap-form")
        browser.button("Calculate verified plan",".ap-form")
        browser.expect(browser.has("Forecast source",".ap-results"),"Forecast-linked browser evidence")
        browser.js("Array.from(document.querySelectorAll('.ap-results details')).at(-1).open=true")
        browser.expect(browser.has("WAPE",".ap-results"),"Evaluated forecast metrics")
        browser.js("document.querySelector('.ap-results').scrollIntoView({block:'start'})")
        priority.shot(browser,run,"advanced-forecast-eoq")
        browser.go("/products/"+product)
        browser.expect(browser.has("Compare recorded supplier prices","body"),"Product context link")
        browser.js("""Array.from(document.querySelectorAll('a')).find(a=>a.innerText==='Compare recorded supplier prices').click()""")
        browser.button("Read ERP evidence",".ap-context")
        browser.expect(browser.has("Current stock evidence",".ap-evidence"),"Authorized ERP context")
        priority.shot(browser,run,"product-supplier-context")
        browser.go("/inventory")
        browser.field("label:nth-child(1) select",product,".inventory-toolbar.modal-fields")
        browser.field("label:nth-child(2) select",site,".inventory-toolbar.modal-fields")
        browser.expect(browser.has("Plan stock rebalancing","body"),"Inventory rebalancing shortcut")
        browser.go("/what-if")
        browser.button("Inventory and procurement",".sim-tabs")
        browser.field("[name=demand]","1000",".sim-card:first-of-type")
        browser.field("[name=days]","365",".sim-card:first-of-type")
        browser.field("[name=available]","1000",".sim-card:first-of-type")
        browser.button("Compare scenarios",".sim-actions")
        browser.expect(browser.has("Evaluate constrained EOQ",".sim-results"),"What-If advanced link")
        browser.js("""Array.from(document.querySelectorAll('.sim-results a')).find(a=>a.innerText==='Evaluate constrained EOQ').click()""")
        browser.expect("Number(document.querySelector('input[name=annualDemand]')?.value)===1000","Hypothetical annual demand preserved")
        browser.actor(buyer,"/purchase-orders")
        browser.button("New purchase order","body")
        browser.field("select[name^=product-]",product,"dialog")
        browser.button("Replenishment advice","dialog")
        browser.field("select",site,"dialog .decision-replenishment-body")
        browser.field("[aria-label='Ordering cost']","100","dialog .decision-replenishment-body")
        browser.field("[aria-label='Holding cost']","2","dialog .decision-replenishment-body")
        browser.button("Calculate advice","dialog")
        browser.expect("!!document.querySelector('dialog .decision-constrained')","Advanced draft options")
        browser.js("document.querySelector('dialog .decision-constrained').open=true")
        for field,value in (("Purchase price (EGP/unit)","5"),("Minimum order","100"),("Order multiple","100"),("Budget per order (EGP)","2600")):
            browser.field(f"[aria-label='{field}']",value,"dialog .decision-constrained")
        browser.button("Calculate constrained quantity","dialog .decision-constrained")
        browser.expect(browser.has("500 EA","dialog .decision-constrained"),"Budget-constrained recommendation")
        browser.button("Revalidate and apply constrained order","dialog .decision-constrained")
        browser.expect("document.querySelector('dialog input[name^=quantity-]').value==='500'","Explicit draft application")
        browser.js("document.querySelector('dialog .decision-constrained').scrollIntoView({block:'center'})")
        priority.shot(browser,run,"purchase-draft-constrained")
        browser.button("Back","dialog")
        browser.actor(admin,"/operations-research?procurement=eoq")
        browser.expect(browser.has("require Manager access","body"),"Admin financial planning restriction")
    finally:
        if browser:browser.socket.close()
        if chrome.poll() is None:chrome.terminate();chrome.wait(timeout=15)

def smoke(run,env,sql,support,password,original):
    api=support.http.api
    def login(email):return api("POST","/auth/login",body={"email":email,"password":password})[1]
    manager,buyer,admin=(login(email) for email in (forecasting.MANAGER,forecasting.BUYER,forecasting.DEMO_ADMIN))
    m,b,a=(session["accessToken"] for session in (manager,buyer,admin))
    prior=forecast.fingerprint(sql)
    site=sql("SELECT id FROM warehouses WHERE code='CAI'")
    other=sql("SELECT id FROM warehouses WHERE code='GZA'")
    options=api("GET","/api/v1/inventory/forecast/options",m)[1]
    products={row["sku"]:row["id"] for row in options["products"]}
    stable,sparse=products["FX2-STABLE"],products["DM-0008"]
    to=date.fromisoformat(options["latestHistoryDate"])
    def post(path,body,token=m,expected=(200,)):return api("POST",BASE+"/"+path,token,body,expected=expected)[1]
    eoq={"annualDemand":10000,"orderingCost":100,"holdingCost":2,"minimum":0,"multiple":1,
         "discount":"ALL_UNITS","tiers":[{"from":0,"unitCost":5}],"baseline":500}
    base=post("eoq",eoq)
    assert base["recommended"]["quantity"]==1000
    assert base["recommended"]["orderingAnnual"]+base["recommended"]["holdingAnnual"]==2000
    constrained=eoq|{"minimum":100,"multiple":100,"orderBudget":2600}
    assert post("eoq",constrained)["recommended"]["quantity"]==500
    assert post("eoq",constrained|{"minimum":600})["status"]=="INFEASIBLE"
    discounts=post("eoq",eoq|{"multiple":100,"maximum":1200,"tiers":[{"from":0,"unitCost":10},{"from":1200,"unitCost":8}]})
    assert discounts["recommended"]["quantity"]==1200
    incremental=post("eoq",eoq|{"minimum":1300,"maximum":1300,"multiple":100,"discount":"INCREMENTAL",
        "tiers":[{"from":0,"unitCost":10},{"from":1200,"unitCost":8}]})
    assert incremental["recommended"]["purchasePerOrder"]==12800
    def offer(name,price,capacity,product="Water"):
        return {"supplier":name,"product":product,"eligible":True,"unitCost":price,"transportPerUnit":0,
            "fixedOrderCost":0,"capacity":capacity,"minimum":0,"multiple":1,"leadDays":3,"provenance":"Explicit verification fixture"}
    purchase={"products":[{"name":"Water","unit":"EA","demand":500,"available":0,"storagePerUnit":1}],
              "offers":[offer("A",8,200),offer("B",10,400),offer("C",12,500)],"budget":6000,"storageCapacity":500,"baseline":[0,0,500]}
    suppliers=post("supplier",purchase)
    assert suppliers["solver"]["objective"]==4600 and suppliers["solver"]["comparison"]["improvement"]==1400
    assert [row["quantity"] for row in suppliers["orders"]]==[200,300]
    assert post("supplier",purchase|{"budget":4599})["solver"]["status"]=="INFEASIBLE"
    for token in (b,a):post("supplier",purchase,token,(403,))
    many=purchase|{"products":[*purchase["products"],{"name":"Rice","unit":"KG","demand":20,"available":5,"storagePerUnit":2}],
        "offers":[*purchase["offers"],offer("D",4,20,"Rice")],"storageCapacity":530,"baseline":None}
    multi=post("supplier",many)
    assert multi["solver"]["objective"]==4660 and multi["orders"][-1]["quantity"]==15
    periods={"unit":"EA","openingAvailable":10,"leadPeriods":1,"unitCost":2,"holdingPerPeriod":1,"orderingCost":3,
        "minimum":0,"multiple":1,"storageCapacity":20,"endingBuffer":0,"budget":100,"demandIncludesCommitments":True,
        "periods":[{"label":"W1","demand":10,"confirmedUnreserved":5,"authorizedIncoming":0,"purchaseCapacity":20},
                   {"label":"W2","demand":15,"confirmedUnreserved":5,"authorizedIncoming":5,"purchaseCapacity":20},
                   {"label":"W3","demand":10,"confirmedUnreserved":0,"authorizedIncoming":0,"purchaseCapacity":20}]}
    schedule=post("periods",periods)
    assert schedule["solver"]["objective"]==46 and [row["endingInventory"] for row in schedule["schedule"]]==[0,0,0]
    assert post("periods",periods|{"openingAvailable":0})["solver"]["status"]=="INFEASIBLE"
    assert post("periods",periods|{"budget":40})["solver"]["status"]=="INFEASIBLE"
    rebal={"unit":"EA","integer":True,"sites":[{"name":"A","available":100,"demand":20,"authorizedIncoming":0,"buffer":30},
           {"name":"B","available":5,"demand":80,"authorizedIncoming":10,"buffer":5}],
           "lanes":[{"source":"A","destination":"B","cost":2,"capacity":40}]}
    rebalance=post("rebalance",rebal)
    assert rebalance["coveredShortage"]==40 and rebalance["remainingShortage"]==30 and rebalance["solver"]["objective"]==80
    context=api("GET",BASE+"/context/"+stable,m)[1]
    assert any(row["available"]==893 for row in context["stock"])
    api("GET",BASE+"/context/"+stable,b,expected=(403,))
    scoped=api("GET",BASE+"/context/"+sparse,m)[1]
    known=[row for row in scoped["stock"] if row["available"] is not None]
    assert len(known)>=2
    source,destination=known[:2]
    erp=post("rebalance-erp",{"productId":sparse,"sites":[{"warehouseId":source["id"],"demand":0,"incoming":0,"buffer":0},
        {"warehouseId":destination["id"],"demand":destination["available"]+5,"incoming":0,"buffer":0}],
        "lanes":[{"source":source["name"],"destination":destination["name"],"cost":2,"capacity":5}]})
    assert erp["solver"]["status"]=="OPTIMAL" and erp["coveredShortage"]<=5
    post("rebalance-erp",{"productId":sparse,"sites":[{"warehouseId":source["id"],"demand":0,"incoming":source["authorizedIncoming"]+1,"buffer":0},
        {"warehouseId":destination["id"],"demand":destination["available"]+5,"incoming":0,"buffer":0}],
        "lanes":[{"source":source["name"],"destination":destination["name"],"cost":2,"capacity":5}]},m,(400,))
    f={"productId":stable,"warehouseId":site,"from":str(to-timedelta(days=89)),"to":str(to),"frequency":"DAILY","horizon":30}
    linked={"forecast":f,"constraints":constrained}
    rich=post("forecast-eoq",linked,b)
    assert rich["optimization"]["recommended"]["quantity"]==500
    post("forecast-eoq",linked|{"constraints":constrained|{"multiple":0.5}},b,(400,))
    direct=api("POST","/api/v1/inventory/forecast",b,f|{"orderingCost":100,"holdingCost":2})[1]
    assert rich["forecast"]["result"]["total"]==direct["result"]["total"]
    limited=post("forecast-eoq",linked|{"forecast":f|{"productId":sparse}},b)
    assert limited["optimization"] is None and limited["forecast"]["result"]["confidence"]=="LIMITED"
    post("forecast-eoq",linked|{"forecast":f|{"warehouseId":other}},b,(404,))
    rich_periods=post("forecast-periods",{"forecast":f|{"from":str(to-timedelta(days=419)),"horizon":90},
        "periodDays":30,"constraints":periods|{"leadPeriods":0,"storageCapacity":1500,"budget":10000,
            "periods":[{"label":f"P{i}","demand":0,"confirmedUnreserved":rich["forecast"]["commitments"]["unreservedDemand"] if i==0 else 0,"authorizedIncoming":0,"purchaseCapacity":2000} for i in range(3)]}})
    assert rich_periods["optimization"] is not None and len(rich_periods["optimization"]["schedule"])==3
    direct_total=rich_periods["forecast"]["result"]["total"]
    assert abs(sum(row["effectiveDemand"] for row in rich_periods["optimization"]["schedule"])-direct_total)<0.00001
    def ask(text,token=m):
        base="/api/v1/assistant/conversations"
        chat=api("POST",base,token,expected=(201,))[1]["id"]
        reply=api("POST",f"{base}/{chat}/messages",token,{"text":text,"requestId":str(uuid4())})[1]
        assert reply["error"] is None,reply["error"]
        return reply["history"]["messages"][-1]
    def metrics(reply):return {row["name"]:row["value"] for row in reply["metrics"]}
    question="Minimize total inventory cost annual:10000 ordering:100 holding:2 price:5 minimum:0 multiple:1"
    answer=ask(question)
    assert metrics(answer)["Recommended order quantity"]==1000
    arabic=ask("أقل تكلفة مخزون annual:١٠٠٠٠ ordering:١٠٠ holding:٢ price:٥ minimum:٠ multiple:١")
    assert metrics(arabic)["Recommended order quantity"]==1000
    assert not ask(question,a)["metrics"]
    typed=ask("solve procurement supplier "+json.dumps(purchase,separators=(",",":")))
    assert metrics(typed)["Modeled procurement cost"]==4600
    results=dict(eoq=base,discounts=discounts,incremental=incremental,suppliers=suppliers,multi=multi,periods=schedule,
        rebalance=rebalance,context=context,forecast=rich,limited=limited,forecastPeriods=rich_periods,assistant=answer,assistantArabic=arabic,assistantSupplier=typed)
    (run/"advanced-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf8")
    browser_checks(run,env,support,manager,buyer,admin,stable,site)
    ai_process[0].terminate();ai_process[0].wait(timeout=15)
    post("forecast-eoq",linked,b,(503,))
    assert post("eoq",eoq)["recommended"]["quantity"]==1000
    fallback=ask(question)
    assert fallback["responseSource"]=="local" and metrics(fallback)["Recommended order quantity"]==1000
    results["fallback"]=fallback
    assert forecast.fingerprint(sql)==prior
    (run/"advanced-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf8")
    print("PASS Advanced procurement mathematical cases, forecast and Assistant parity, scope, draft-only application, Chrome and ERP fingerprints.",flush=True)

if __name__=="__main__":
    assert "--fresh" in sys.argv
    priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55500,18900,15900,19900
    priority.API,priority.UI="http://127.0.0.1:18900","http://127.0.0.1:15900"
    with socket.socket() as listener:listener.bind(("127.0.0.1",18100))
    try:priority.main(sys.modules[__name__])
    except KeyboardInterrupt:pass
