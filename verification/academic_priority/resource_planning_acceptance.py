"""Guarded resource planning acceptance; reuse academic restoration and fixture helpers."""
from datetime import date,timedelta
from uuid import uuid4
import json,sys,socket,subprocess,shutil
import advanced_procurement_acceptance as phase1
import forecast_acceptance as footprint
import forecast_v2_acceptance as fixtures
import ai_acceptance as ai
import or_workspace as priority
RUN_PREFIX='rpv2-'
BUILD_POINTER='rp-build.txt'
ADDITIONAL_VERSIONS=(44,45,46)
MOCK_OTP=False
restore_disposable=phase1.restore_disposable
check_legacy_login=phase1.check_legacy_login
def add_fixtures(sql,password,product):
    result=phase1.add_fixtures(sql,password,product)
    sql("INSERT INTO vehicles(id,registration_number,capacity,capacity_unit,is_active,volume_capacity_m3) VALUES('62000000-0000-4000-8000-000000009901','RPV2-LOAD',10,'kg',true,10)")
    sql("UPDATE products SET weight=1,volume=1,dispatch_dimensions_verified=true WHERE sku='FX2-STABLE'")
    return result
populate_preview=phase1.populate_preview
preview_instructions=phase1.preview_instructions
configure_environment=phase1.configure_environment
BASE='/api/v1/optimization/resources/'
REGRESSION_ONLY='--regression-only' in sys.argv
STOP_APP_BEFORE_REGRESSION=True
processes=[]
def start_services(run,env,support):
    env['JAVA_TOOL_OPTIONS']='-Xms64m -Xmx512m'
    ai.AI_PORT=18101;ai.AI='http://127.0.0.1:18101'
    processes[:]=ai.start_services(run,env,support);return processes

def regression(run,env,build,data,pg_bin,password):
    settings={key:value for key,value in env.items() if not key.startswith(('AI_','DB_','SPRING_'))}
    settings.update(JAVA_TOOL_OPTIONS='-Xms48m -Xmx384m -XX:ActiveProcessorCount=2 -XX:ReservedCodeCacheSize=64m',MAVEN_OPTS='-Xms48m -Xmx256m',E_TEST_PGDATA=str(data),E_TEST_DB_PORT='55501',E_TEST_DB_PASSWORD=password,E_TEST_PG_CLIENT_BIN=str(pg_bin),TEMP=str(run),TMP=str(run))
    tests='ResourcePlanningTest,AdvancedProcurementTest,OptimizationServiceTest,AssistantPostgresIntegrationTest,AssistantQuestionTest,ForecastServiceTest,ManagementForecastTest,BusinessSimulationTest,FinancialModelsTest,SalesWorkflowPostgresIntegrationTest#confirmsWithAuditedOverridesAndIssuesPartialStockExactlyOnce'
    with (run/'java-regression.log').open('wb') as log:
        result=subprocess.run([shutil.which('mvn.cmd'),'-o',f'-Dmaven.repo.local={priority.ARTIFACTS/"forecast-build-v1/maven-cache"}','-q',f'-DargLine=-javaagent:{priority.ARTIFACTS/"forecast-build-v1/maven-cache/net/bytebuddy/byte-buddy-agent/1.15.11/byte-buddy-agent-1.15.11.jar"}',f'-Dtest={tests}','test'],cwd=build/'backend',env=settings,stdout=log,stderr=subprocess.STDOUT,timeout=210,creationflags=priority.WINDOW)
    assert result.returncode==0,run/'java-regression.log'

def activity(name,cost,benefit,maximum=5):
    return dict(name=name,unit='EA',domain='LOTS',eligible=True,minimum=0,maximum=maximum,multiple=1,cost=cost,fixedCost=0,contribution=benefit,coverage=1,use={'Labor':1})
def browser_checks(run,env,support,manager,buyer,product,site):
    chrome=priority.launch(run,'chrome',[str(support.CHROME_EXE),'--headless=new','--disable-gpu','--no-sandbox','--disable-background-networking','--no-first-run','--remote-debugging-address=127.0.0.1',f'--remote-debugging-port={priority.CHROME_PORT}',f'--user-data-dir={run/"chrome"}','about:blank'],env)
    browser=None
    try:
        support.wait_http(support.CHROME+'/json/list',chrome,'Chrome');browser=support.Browser()
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False);browser.go('/login')
        browser.actor(manager,'/operations-research?resource=capacity')
        for mode,label,proof in [('capacity','Product mix and capacity','12'),('load','Delivery load recommendation','49'),('assignment','Resource assignment','9'),('transport','Multi-product distribution','12'),('strategies','Compare decision strategies','Strategy 3')]:
            browser.button(label,'.decision-objectives');browser.button('Load synthetic reference','.ap-form');browser.button('Calculate recommended decision','.ap-form')
            browser.expect(browser.has(proof,'.ap-results'),mode+' result');browser.expect(browser.has('OPTIMAL','.ap-results'),mode+' verified')
            browser.js("document.querySelector('.ap-results').scrollIntoView({block:'start'})");priority.shot(browser,run,'resource-'+mode)
            if mode=='load':
                browser.field('.ap-context select','62000000-0000-4000-8000-000000009901','.ap-form');browser.button('Calculate recommended decision','.ap-form');browser.expect(browser.has('49','.ap-results'),'ERP vehicle capacity result');priority.shot(browser,run,'resource-vehicle-context')
        browser.field('.ap-context select','capacity-compare','.ap-form');browser.button('Load synthetic reference','.ap-form');browser.button('Calculate recommended decision','.ap-form');browser.expect(browser.has('Strategy 2','.ap-results'),'What-If capacity comparison');browser.js("document.querySelector('.ap-results').scrollIntoView({block:'start'})");priority.shot(browser,run,'resource-what-if')
        browser.call('Emulation.setDeviceMetricsOverride',width=390,height=844,deviceScaleFactor=1,mobile=True)
        browser.js("document.querySelector('.sidebar-open .mobile-close')?.click()")
        browser.expect("document.querySelector('.sidebar').getBoundingClientRect().right<=1",'Navigation closed');browser.expect('document.documentElement.scrollWidth<=innerWidth+1','Responsive width');priority.shot(browser,run,'resource-mobile')
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go('/products/'+product);browser.expect(browser.has('Product mix recommendation','body'),'Product contextual action')
        browser.button('Product mix recommendation','body')
        browser.field('select',site,'.ap-block .ap-form')
        for field,value in [('maximum','10'),('cost','1'),('contribution','2'),('hours','1'),('availableHours','5'),('budget','10')]:browser.field('input[name='+field+']',value,'.ap-block .ap-form')
        browser.button('Calculate product recommendation','.ap-block .ap-form');browser.expect(browser.has('Recommended quantity 5 EA','.ap-notice[role=status]'),'Embedded canonical result')
        browser.js("Array.from(document.querySelectorAll('.ap-notice')).find(el=>el.innerText.includes('Recommended quantity')).scrollIntoView({block:'center'})")
        priority.shot(browser,run,'resource-product-context')
        browser.go('/deliveries');browser.expect(browser.has('Delivery load recommendation','body'),'Delivery context');priority.shot(browser,run,'resource-delivery-context')
        browser.actor(buyer,'/operations-research?resource=capacity');browser.expect(browser.has('Your assigned roles do not grant access','body'),'Purchasing denied specialist scope')
    finally:
        if browser:browser.socket.close()
        if chrome.poll() is None:chrome.terminate();chrome.wait(timeout=15)

def smoke(run,env,sql,support,password,original):
    if REGRESSION_ONLY:
        print('Running isolated native regression only; API and Chrome evidence retained from preceding successful smoke.',flush=True);return
    api=support.http.api
    def login(email):return api('POST','/auth/login',body={'email':email,'password':password})[1]
    manager,buyer,admin=(login(email) for email in (fixtures.MANAGER,fixtures.BUYER,fixtures.DEMO_ADMIN));m,b,a=(v['accessToken'] for v in (manager,buyer,admin))
    before=footprint.fingerprint(sql)
    def post(path,body,token=m,expected=(200,)):return api('POST',BASE+path,token,body,expected=expected)[1]
    plan=dict(resources=[dict(name='Labor',unit='hours',capacity=5)],activities=[activity('A',2,3),activity('B',1,1)],objective='CONTRIBUTION',budget=8)
    capacity=post('capacity',plan);assert capacity['totalContribution']==12
    for token in (b,a):post('capacity',plan,token,(403,))
    load=dict(weightCapacity=10,volumeCapacity=10,items=[dict(name=name,unit='order',indivisible=True,eligible=True,quantity=1,weight=w,volume=v,benefit=benefit) for name,w,v,benefit in [('A',6,3,30),('B',5,4,24),('C',5,4,25),('D',4,1,18)]])
    loaded=post('load',load);assert loaded['totalContribution']==49
    vehicle=post('erp-load',dict(vehicleId='62000000-0000-4000-8000-000000009901',assumptions=load['items'],measuredItems=[]));assert vehicle['totalContribution']==49
    assert post('load',load|{'volumeCapacity':4})['totalContribution']==48
    teams=[dict(name=n,capacity=1,maximumTasks=1) for n in 'ABC'];tasks=[dict(name=str(i),workload=1,mandatory=True,priority=1) for i in range(1,4)]
    matches=[dict(team='ABC'[i],task=str(j+1),eligible=True,cost=c) for i,row in enumerate([[9,2,7],[6,4,3],[5,8,1]]) for j,c in enumerate(row)]
    assignment=dict(teams=teams,tasks=tasks,matches=matches,balanceWorkload=False)
    assigned=post('assignment',assignment);assert assigned['totalCost']==9
    assert post('assignment',assignment|{'matches':[x for x in matches if x['task']!='1']})['solver']['status']=='INFEASIBLE'
    transport=dict(products=[dict(name='Water',unit='EA',integer=True,weight=1,volume=1),dict(name='Rice',unit='KG',integer=True,weight=2,volume=1)],stocks=[dict(origin='A',product='Water',available=3),dict(origin='A',product='Rice',available=2),dict(origin='B',product='Water',available=3)],demands=[dict(destination='C',product='Water',quantity=4),dict(destination='C',product='Rice',quantity=2)],routes=[dict(name='AC',origin='A',destination='C',weightCapacity=6,volumeCapacity=10,fixedCost=0),dict(name='BC',origin='B',destination='C',weightCapacity=3,volumeCapacity=10,fixedCost=0)],offers=[dict(route='AC',product='Water',costPerUnit=1,eligible=True),dict(route='AC',product='Rice',costPerUnit=2,eligible=True),dict(route='BC',product='Water',costPerUnit=3,eligible=True)])
    shipped=post('transport',transport);assert shipped['totalCost']==12
    strategies=post('strategies',dict(plan=plan,coverageThresholds=[2,4,6]));assert [r['totalCost'] for r in strategies]==[2,4,None]
    comparison=post('compare',dict(capacityPlans=[plan,plan|{'budget':6}]));assert [r['totalContribution'] for r in comparison]==[12,9]
    freight=post('compare',dict(transportPlans=[transport,transport|{'offers':[o|{'costPerUnit':o['costPerUnit']+1} for o in transport['offers']]}]));assert [r['totalCost'] for r in freight]==[12,18]
    options=api('GET','/api/v1/inventory/forecast/options',m)[1];products={row['sku']:row['id'] for row in options['products']};product=products['FX2-STABLE'];site=sql("SELECT id FROM warehouses WHERE code='CAI'");sparse=products['DM-0008']
    measured=post('erp-load',dict(vehicleId='62000000-0000-4000-8000-000000009901',assumptions=[],measuredItems=[dict(productId=product,name='Measured fixture',indivisible=False,eligible=True,quantity=12,benefit=2)]));assert measured['totalContribution']==20
    single=dict(resources=[dict(name='Labor',unit='hours',capacity=1000)],activities=[activity('A',1,2,1000)],objective='CONTRIBUTION')
    erp=post('erp-capacity',dict(productId=product,warehouseId=site,plan=single,activity='A'));assert erp['decisions'][0]['quantity']==893
    to=date.fromisoformat(options['latestHistoryDate']);f=dict(productId=product,warehouseId=site,from_=str(to-timedelta(days=89)),to=str(to),frequency='DAILY',horizon=30);f['from']=f.pop('from_')
    forecast=post('forecast-capacity',dict(forecast=f,plan=single,activity='A'));assert forecast['optimization']['decisions'][0]['quantity']==295
    limited=post('forecast-capacity',dict(forecast=f|{'productId':sparse},plan=single,activity='A'));assert limited['optimization'] is None
    erptransport=dict(plan=dict(products=[dict(name='Water',unit='EA',integer=True,weight=1,volume=1)],stocks=[],demands=[dict(destination='C',product='Water',quantity=10)],routes=[dict(name='AC',origin='A',destination='C',weightCapacity=10,volumeCapacity=10,fixedCost=0)],offers=[dict(route='AC',product='Water',costPerUnit=2,eligible=True)]),bindings=[dict(productId=product,warehouseId=site,origin='A',product='Water')]);actual=post('erp-transport',erptransport);assert actual['totalCost']==20
    def ask(question,token=m):
        base='/api/v1/assistant/conversations';chat=api('POST',base,token,expected=(201,))[1]['id'];reply=api('POST',f'{base}/{chat}/messages',token,{'text':question,'requestId':str(uuid4())})[1];assert reply['error'] is None;return reply['history']['messages'][-1]
    question='solve resource load '+json.dumps(load,separators=(',',':'));reply=ask(question);assert any(row['value']==49 for row in reply['metrics'])
    arabic=ask('\u062a\u062d\u0645\u064a\u0644 \u0627\u0644\u0637\u0644\u0628\u0627\u062a');assert arabic['analysis']['status']=='ASSUMPTIONS_REQUIRED' and arabic['analysis']['path'].endswith('resource=load')
    arabic_load=load|{'items':[row|{'name':'\u0637\u0644\u0628 '+row['name']} for row in load['items']]};arabic_solved=ask('solve resource load '+json.dumps(arabic_load,separators=(',',':'),ensure_ascii=False));assert any(row['value']==49 for row in arabic_solved['metrics'])
    data=dict(capacity=capacity,load=loaded,vehicle=vehicle,measured=measured,assignment=assigned,transport=shipped,strategies=strategies,comparison=comparison,freight=freight,erp=erp,forecast=forecast,limited=limited,erpTransport=actual,assistant=reply,arabic=arabic,arabicSolved=arabic_solved)
    (run/'resource-results.json').write_text(json.dumps(data,indent=2,ensure_ascii=False),encoding='utf8')
    browser_checks(run,env,support,manager,buyer,product,site)
    processes[0].terminate();processes[0].wait(timeout=15)
    fallback=ask(question);assert fallback['responseSource']=='local' and any(row['value']==49 for row in fallback['metrics'])
    assert footprint.fingerprint(sql)==before
    data['fallback']=fallback;(run/'resource-results.json').write_text(json.dumps(data,indent=2,ensure_ascii=False),encoding='utf8')
    print('PASS resource reference cases, authorization, ERP and forecast parity, Assistant, Chrome and unchanged ERP fingerprint.',flush=True)

if __name__=='__main__':
    assert '--fresh' in sys.argv
    if REGRESSION_ONLY:
        assert '--regression' in sys.argv and '--preview' not in sys.argv
        sys.argv.remove('--regression-only')
    priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55501,18901,15901,19901
    priority.API,priority.UI='http://127.0.0.1:18901','http://127.0.0.1:15901'
    with socket.socket() as listener:listener.bind(('127.0.0.1',18101))
    try:priority.main(sys.modules[__name__])
    except KeyboardInterrupt:pass
