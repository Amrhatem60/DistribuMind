"""Isolated acceptance for Decision Intelligence and embedded forecast advice."""
from uuid import uuid4
from datetime import date, timedelta
import json
import shutil
import socket
import subprocess
import sys

import ai_acceptance as ai
import forecast_acceptance as forecast
import forecast_v2_acceptance as forecast_v2
import assistant_v2_acceptance as assistant
import or_workspace as priority

RUN_PREFIX="decision-v2-"
BUILD_POINTER="decision-v2-build.txt"
ADDITIONAL_VERSIONS=(44,45,46)
MOCK_OTP=False
restore_disposable=forecast_v2.restore_disposable
check_legacy_login=forecast_v2.check_legacy_login
configure_environment=assistant.configure_environment
ai_process=[]

def add_fixtures(sql,password,product):
    forecast_v2.add_fixtures(sql,password,product)
    sql(f"""INSERT INTO warehouse_assignments(warehouse_id,user_id,kind,assigned_by,assignment_reason)
         SELECT w.id,b.id,'MEMBER',m.id,'Decision V2 isolated fixture'
         FROM warehouses w CROSS JOIN users b CROSS JOIN users m
         WHERE w.code='CAI' AND b.email='{forecast_v2.BUYER}' AND m.email='{forecast_v2.MANAGER}'
         ON CONFLICT DO NOTHING""")
    sql("UPDATE sales_orders SET created_at=clock_timestamp() WHERE order_number='FX2-OPEN'")
    return password

def populate_preview(sql,password,run):
    forecast_v2.populate_preview(sql,password,run)
    (run/"purchase-preview-login.txt").write_text(f"Email: {forecast_v2.BUYER}\nPassword: {password}\n",encoding="utf8")

def preview_instructions(run):
    forecast_v2.preview_instructions(run)
    print("Purchasing preview credentials:",run/"purchase-preview-login.txt",flush=True)

def start_services(run,env,support):
    ai.AI_PORT=18098
    ai.AI="http://127.0.0.1:18098"
    ai_process[:]=ai.start_services(run,env,support)
    return ai_process

def regression(run,env,build,data,pg_bin,password):
    settings={key:value for key,value in env.items() if not key.startswith(("AI_","DB_","SPRING_"))}
    settings.update(E_TEST_PGDATA=str(data),E_TEST_DB_PORT="55498",E_TEST_DB_PASSWORD=password,
                    E_TEST_PG_CLIENT_BIN=str(pg_bin),TEMP=str(run),TMP=str(run))
    tests=("OptimizationServiceTest,AssistantPostgresIntegrationTest,AssistantQuestionTest,AiServiceClientTest,"
           "ForecastServiceTest,ManagementForecastTest,BusinessSimulationTest,FinancialModelsTest,"
           "SalesWorkflowPostgresIntegrationTest#confirmsWithAuditedOverridesAndIssuesPartialStockExactlyOnce")
    with (run/"java-regression.log").open("wb") as log:
        result=subprocess.run([shutil.which("mvn.cmd"),"-o",f"-Dmaven.repo.local={priority.ARTIFACTS/'forecast-build-v1/maven-cache'}",
            "-q",f"-Dtest={tests}","test"],cwd=build/"backend",env=settings,stdout=log,stderr=subprocess.STDOUT,
            timeout=210,creationflags=priority.WINDOW)
    assert result.returncode==0,run/"java-regression.log"

def browser_checks(run,env,support,manager,buyer,admin,product,site,sparse,expected):
    chrome=priority.launch(run,"chrome",[str(support.CHROME_EXE),"--headless=new","--disable-gpu","--no-sandbox",
        "--disable-background-networking","--no-first-run","--remote-debugging-address=127.0.0.1",
        f"--remote-debugging-port={priority.CHROME_PORT}",f"--user-data-dir={run/'chrome'}","about:blank"],env)
    browser=None
    try:
        support.wait_http(support.CHROME+"/json/list",chrome,"Chrome")
        browser=support.Browser()
        browser.call("Emulation.setDeviceMetricsOverride",width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go("/login")
        browser.actor(manager,"/operations-research")
        browser.expect(browser.has("Decision Intelligence","h1"),"Compatible route")
        browser.expect("!document.body.innerText.includes('Mathematical Formulation')","No formulation panel")
        browser.button("Load demonstration",".or-workspace")
        priority.shot(browser,run,"decision-workspace")
        browser.button("Solve scenario",".or-workspace")
        browser.expect(browser.has("3,100",".or-output"),"Transportation result unchanged")
        browser.js("document.querySelector('.or-output').scrollIntoView({block:'start'})")
        priority.shot(browser,run,"decision-transportation")
        browser.button("Advanced Optimization",".or-workspace")
        browser.expect("document.body.innerText.includes('Model')","Advanced controls")
        browser.go("/products/"+product)
        browser.expect(browser.has("Inventory planning","body"),"Product context")
        def advice(scope):
            browser.button("Replenishment advice",scope)
            browser.field("select",site,scope+" .decision-replenishment-body")
            browser.field("[aria-label='Ordering cost']","100",scope+" .decision-replenishment-body")
            browser.field("[aria-label='Holding cost']","2",scope+" .decision-replenishment-body")
            browser.button("Calculate advice",scope+" .decision-replenishment-body")
            browser.expect(browser.has("Economic order quantity",scope+" .decision-replenishment-body"),"Context forecast")
        advice(".decision-replenishment")
        browser.js("document.querySelector('.decision-replenishment').scrollIntoView({block:'center'})")
        priority.shot(browser,run,"product-replenishment")
        browser.go("/inventory")
        browser.field("label:nth-child(1) select",product,".inventory-toolbar.modal-fields")
        browser.field("label:nth-child(2) select",site,".inventory-toolbar.modal-fields")
        advice(".decision-replenishment")
        browser.js("document.querySelector('.decision-replenishment').scrollIntoView({block:'center'})")
        priority.shot(browser,run,"inventory-replenishment")
        browser.actor(buyer,"/purchase-orders")
        browser.button("New purchase order","body")
        browser.field("select[name^=product-]",product,"dialog")
        advice("dialog .decision-replenishment")
        browser.expect("!!Array.from(document.querySelectorAll('dialog button')).find(b=>b.innerText.includes('Apply EOQ to draft'))","Eligible draft suggestion")
        browser.js("Array.from(document.querySelectorAll('dialog button')).find(b=>b.innerText.includes('Apply EOQ to draft')).click()")
        browser.expect(f"Number(document.querySelector('dialog input[name^=quantity-]').value) === {expected}","Explicit quantity applied")
        browser.js("document.querySelector('dialog .decision-replenishment-body').scrollIntoView({block:'center'})")
        priority.shot(browser,run,"purchase-draft-eoq")
        browser.field("select[name^=product-]",sparse,"dialog")
        browser.expect("document.querySelector('dialog input[name^=quantity-]').value === ''","Applied quantity cleared for a different product")
        advice("dialog .decision-replenishment")
        browser.expect(browser.has("Limited confidence","dialog .decision-replenishment"),"Sparse advice warning")
        browser.expect("!Array.from(document.querySelectorAll('dialog button')).some(b=>b.innerText.includes('Apply EOQ to draft'))","Limited forecast cannot apply EOQ")
        browser.button("Back","dialog")
        browser.actor(manager,"/demand-planning?"+f"productId={product}&warehouseId={site}&horizon=30")
        browser.expect("document.querySelector('[name=productId]')?.value === "+json.dumps(product),"Forecast context prefill")
        browser.js("document.querySelector('.forecast-assumptions').open=true")
        browser.field("[name=orderingCost]","100","main")
        browser.field("[name=holdingCost]","2","main")
        browser.button("Generate forecast","main")
        browser.expect(browser.has("Expected issues",".forecast-results"),"Forecast ready")
        browser.js("document.querySelector('.forecast-assumptions').open=false")
        for title,name,proof in (("Forecast Overview","overview","Demand history and forecast"),
                                 ("Model Analysis","models","Model comparison"),
                                 ("Inventory Planning","inventory","Projected remaining inventory"),
                                 ("Data Quality","quality","Observed coverage")):
            browser.button(title,".forecast-tabs")
            browser.expect(browser.has(proof,"[role=tabpanel]"),title)
            browser.js("document.querySelector('.forecast-tabs').scrollIntoView({block:'start'})")
            priority.shot(browser,run,"forecast-desktop-"+name)
        browser.button("Inventory Planning",".forecast-tabs")
        browser.expect(browser.has("Review EOQ in Decision Intelligence",".forecast-results"),"Eligible EOQ link")
        browser.js("""Array.from(document.querySelectorAll('.forecast-results a')).find(a=>a.innerText.includes('Review EOQ')).click()""")
        browser.expect(browser.has("Eligible forecast",".or-workspace"),"EOQ assumptions transferred")
        browser.button("Solve scenario",".or-workspace")
        browser.expect(browser.has("Annual relevant cost",".or-output"),"EOQ solve from forecast")
        browser.go(f"/demand-planning?productId={product}&warehouseId={site}&horizon=30")
        browser.button("Generate forecast","main")
        browser.expect(browser.has("Expected issues",".forecast-results"),"Forecast for allocation")
        browser.button("Inventory Planning",".forecast-tabs")
        browser.js("""Array.from(document.querySelectorAll('.forecast-results a')).find(a=>a.innerText.includes('Plan warehouse allocation')).click()""")
        browser.button("Start from stock",".or-import")
        browser.expect("Number(document.querySelector('[aria-label=\"Required quantity 1\"]').value) >= 295.714","Forecast allocation requirement")
        browser.expect("document.querySelector('[aria-label=\"Unit cost 1\"]').value === ''","Missing shipping costs stay blank")
        browser.go("/what-if")
        browser.button("Inventory and procurement",".sim-tabs")
        browser.field("[name=demand]","1000",".sim-card:first-of-type")
        browser.field("[name=days]","365",".sim-card:first-of-type")
        browser.field("[name=available]","1000",".sim-card:first-of-type")
        browser.button("Compare scenarios",".sim-actions")
        browser.expect(browser.has("Annualized demand",".sim-results"),"What-If annual demand")
        browser.js("""Array.from(document.querySelectorAll('.sim-results a')).find(a=>a.innerText.includes('Review hypothetical')).click()""")
        browser.expect("Number(document.querySelector('[aria-label=\"Annual demand\"]')?.value) === 1000","Hypothetical demand transferred")
        browser.go("/sales-orders")
        browser.expect(browser.has("Optimize product mix","body"),"Sales optimization entry")
        browser.button("View","tr",containing="FX2-OPEN")
        browser.expect(browser.has("Plan reserved order shipment","dialog"),"Order-specific reserved quantity")
        browser.js("""Array.from(document.querySelectorAll('dialog a')).find(a=>a.innerText==='Plan reserved order shipment').click()""")
        browser.expect("Number(document.querySelector('[aria-label=\"Supply 1\"]')?.value)===7","Reserved shipment supply imported")
        browser.expect("document.querySelector('[aria-label=\"Unit cost 1\"]').value===''","Missing route cost withheld")
        browser.field('[aria-label="Unit cost 1"]',"5",".or-form")
        browser.button("Solve scenario",".or-form")
        browser.expect(browser.has("35 EGP",".or-output"),"Reserved-order advisory result")
        browser.go("/sales-orders")
        browser.expect(browser.has("Optimize product mix","body"),"Sales optimization entry")
        browser.js("""Array.from(document.querySelectorAll('a')).find(a=>a.innerText==='Optimize product mix').click()""")
        browser.expect(browser.has("Products or activities",".or-form"),"Sales contribution planning link")
        browser.go("/deliveries")
        browser.expect(browser.has("Transportation planning","body"),"Delivery optimization entry")
        browser.js("""Array.from(document.querySelectorAll('a')).find(a=>a.innerText==='Transportation planning').click()""")
        browser.expect(browser.has("Decision Intelligence","h1"),"Delivery planning link")
        browser.go(f"/demand-planning?productId={sparse}&warehouseId={site}&horizon=30")
        browser.button("Generate forecast","main")
        browser.expect(browser.has("Limited-confidence baseline",".forecast-results") + " || " + browser.has("Limited confidence",".forecast-results"),"Sparse confidence")
        browser.call("Emulation.setDeviceMetricsOverride",width=390,height=844,deviceScaleFactor=1,mobile=True)
        browser.js("document.querySelector('.sidebar-open .mobile-close')?.click()")
        browser.expect("document.querySelector('.sidebar').getBoundingClientRect().right <= 1","Mobile closed navigation")
        browser.expect("document.documentElement.scrollWidth<=innerWidth+1","Mobile width")
        browser.js("document.querySelector('.forecast-tabs').scrollIntoView({block:'start'})")
        priority.shot(browser,run,"forecast-mobile-sparse")
        browser.call("Emulation.setDeviceMetricsOverride",width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.actor(manager,"/assistant")
        question="What is the cheapest way to distribute units:500 product:FX2-STABLE costs:CAI=5?"
        browser.field("#assistant-question",question,".assistant-composer")
        browser.js("document.querySelector('.assistant-composer').requestSubmit()")
        browser.expect(browser.has("2,500",".chat-assistant"),"Embedded Assistant result")
        priority.shot(browser,run,"assistant-optimization")
        browser.actor(admin,"/operations-research")
        browser.expect(browser.has("Decision Intelligence","h1"),"Admin advisory access")
        browser.actor(buyer,"/operations-research")
        browser.expect(browser.has("assigned roles do not grant access","body"),"Purchasing advanced solver restriction")
    finally:
        if browser: browser.socket.close()
        if chrome.poll() is None:
            chrome.terminate()
            chrome.wait(timeout=15)

def smoke(run,env,sql,support,password,original):
    api=support.http.api
    def login(email): return api("POST","/auth/login",body={"email":email,"password":password})[1]
    manager,buyer,admin=(login(email) for email in (forecast_v2.MANAGER,forecast_v2.BUYER,forecast_v2.DEMO_ADMIN))
    m,b,a=(row["accessToken"] for row in (manager,buyer,admin))
    site=sql("SELECT id FROM warehouses WHERE code='CAI'")
    other=sql("SELECT id FROM warehouses WHERE code='GZA'")
    prior=forecast.fingerprint(sql)
    po=sql("SELECT id FROM purchase_orders WHERE po_number='FX2-APPROVED'")
    api("POST",f"/api/v1/purchase-orders/{po}/approve",b,expected=(403,))
    item=sql(f"SELECT id FROM purchase_order_items WHERE purchase_order_id='{po}' ORDER BY id LIMIT 1")
    api("POST","/api/v1/goods-receipts",b,{"purchaseOrderId":po,"warehouseId":site,"receivedDate":"2026-12-18",
        "items":[{"purchaseOrderItemId":item,"receivedQuantity":1,"acceptedQuantity":1}]},expected=(403,))
    base="/api/v1/assistant/conversations"
    def ask(text,token=m,chat=None):
        chat=chat or api("POST",base,token,expected=(201,))[1]["id"]
        response=api("POST",f"{base}/{chat}/messages",token,{"text":text,"requestId":str(uuid4())})[1]
        assert response["error"] is None,response["error"]
        return response["history"]["messages"][-1]
    def metrics(row): return {item["name"]:item["value"] for item in row["metrics"]}
    results={}
    for text,label,expected in (("Explain the transportation demo","Optimal transportation cost",3100),
      ("Explain the linear programming demo","Verified objective",420),("Explain the warehouse allocation demo","Verified objective",320),
      ("Explain the resource allocation demo","Verified objective",2960),("Explain the EOQ demo","Verified objective",2000)):
        row=ask(text)
        assert metrics(row)[label]==expected
        results[text]=row
    chat=api("POST",base,m,expected=(201,))[1]["id"]
    ask("Explain the transportation demo",chat=chat)
    follow=ask("Explain why this transportation solution is cheaper",chat=chat)
    assert metrics(follow)["Verified savings"]==2900
    results["followup"]=follow
    question="What is the cheapest way to distribute units:500 product:FX2-STABLE costs:CAI=5?"
    embedded=ask(question)
    assert metrics(embedded)["Optimal transportation cost"]==2500
    arabic=ask("أرخص طريقة لتوزيع ٥٠٠ وحدة product:FX2-STABLE costs:CAI=5؟")
    assert metrics(arabic)["Optimal transportation cost"]==2500
    direct_allocation=api("POST","/api/v1/optimization/solve",m,{"type":"TRANSPORTATION","quantityUnit":"EA",
        "objectiveUnit":"EGP","allocation":{"integer":True,"sources":[{"name":"CAI","capacity":893}],
        "demands":[{"name":"Requirement","quantity":500}],"routes":[{"name":"CAI","source":"CAI","demand":"Requirement","unitCost":5}]}})[1]
    assert direct_allocation["objective"]==metrics(embedded)["Optimal transportation cost"]
    assert metrics(ask(question,a))=={}
    assert not ask("What is the cheapest way to distribute units:500 product:FX2-STABLE?")["metrics"]
    results.update(embedded=embedded,embeddedArabic=arabic)
    options=api("GET","/api/v1/inventory/forecast/options",m)[1]
    products={row["sku"]:row["id"] for row in options["products"]}
    stable,sparse=products["FX2-STABLE"],products["DM-0008"]
    to=date.fromisoformat(options["latestHistoryDate"])
    request={"productId":stable,"warehouseId":site,"from":str(to-timedelta(days=89)),"to":str(to),
             "frequency":"DAILY","horizon":30,"orderingCost":100,"holdingCost":2}
    direct=api("POST","/api/v1/inventory/forecast",m,request)[1]
    assert direct["eoq"] is not None
    buyer_direct=api("POST","/api/v1/inventory/forecast",b,request)[1]
    assert buyer_direct["eoq"]==direct["eoq"]
    api("POST","/api/v1/inventory/forecast",b,request|{"warehouseId":other},expected=(404,))
    sparse_result=api("POST","/api/v1/inventory/forecast",m,request|{"productId":sparse})[1]
    assert sparse_result["result"]["confidence"]=="LIMITED" and sparse_result["eoq"] is None
    answer=ask("What is the optimal purchase quantity for product:FX2-STABLE warehouse:CAI ordering:100 holding:2?")
    assert metrics(answer)["EOQ"]==direct["eoq"]["orderQuantity"],metrics(answer)
    results.update(forecast=direct,sparse=sparse_result,assistantEoq=answer)
    unit=sql(f"SELECT u.allows_decimal FROM products p JOIN units u ON u.id=p.unit_id WHERE p.id='{stable}'")=="t"
    from math import ceil
    expected=ceil(direct["eoq"]["orderQuantity"]*1000)/1000 if unit else ceil(direct["eoq"]["orderQuantity"])
    (run/"decision-v2-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf8")
    browser_checks(run,env,support,manager,buyer,admin,stable,site,sparse,expected)
    ai_process[0].terminate()
    ai_process[0].wait(timeout=15)
    fallback=ask(question)
    assert fallback["responseSource"]=="local" and metrics(fallback)["Optimal transportation cost"]==2500
    unavailable=ask("What is the optimal purchase quantity for product:FX2-STABLE warehouse:CAI ordering:100 holding:2?")
    assert unavailable["analysis"]["status"]=="SERVICE_UNAVAILABLE"
    results.update(providerFallback=fallback,forecastUnavailable=unavailable)
    (run/"decision-v2-results.json").write_text(json.dumps(results,ensure_ascii=False,indent=2),encoding="utf8")
    assert forecast.fingerprint(sql)==prior
    print("PASS Decision Intelligence models, Assistant, forecast context, draft-only advice and browser acceptance.",flush=True)

if __name__=="__main__":
    assert "--fresh" in sys.argv
    priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55498,18898,15898,19898
    priority.API,priority.UI="http://127.0.0.1:18898","http://127.0.0.1:15898"
    with socket.socket() as listener: listener.bind(("127.0.0.1",18098))
    try: priority.main(sys.modules[__name__])
    except KeyboardInterrupt: pass
