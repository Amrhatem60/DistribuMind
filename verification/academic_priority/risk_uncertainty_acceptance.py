"""Guarded Risk & Uncertainty acceptance on the isolated academic restore."""
from datetime import date,timedelta
from uuid import uuid4
from pathlib import Path
from time import monotonic
import ctypes as c
import json,sys,socket,subprocess,shutil
import resource_planning_acceptance as phase2
import forecast_acceptance as footprint
import forecast_v2_acceptance as fixtures
import ai_acceptance as ai
import or_workspace as priority

RUN_PREFIX='ruv3-'
BUILD_POINTER='ru-build.txt'
ADDITIONAL_VERSIONS=(44,45,46)
MOCK_OTP=False
STOP_APP_BEFORE_REGRESSION=True
REGRESSION_ONLY='--regression-only' in sys.argv
restore_disposable=phase2.restore_disposable
check_legacy_login=phase2.check_legacy_login
add_fixtures=phase2.add_fixtures
populate_preview=phase2.populate_preview
preview_instructions=phase2.preview_instructions
configure_environment=phase2.configure_environment
BASE='/api/v1/optimization/risk/'
processes=[]

class Memory(c.Structure):
    _fields_=[('length',c.c_ulong),('load',c.c_ulong),('total_phys',c.c_ulonglong),('avail_phys',c.c_ulonglong),('total_page',c.c_ulonglong),('avail_page',c.c_ulonglong),('total_virtual',c.c_ulonglong),('avail_virtual',c.c_ulonglong),('avail_extended',c.c_ulonglong)]

def check_resources(run=None,stage='preflight'):
    m=Memory();m.length=c.sizeof(m)
    if not c.windll.kernel32.GlobalMemoryStatusEx(c.byref(m)):raise RuntimeError('Windows memory preflight unavailable.')
    actual=(m.avail_phys//2**20,m.avail_page//2**20,shutil.disk_usage('C:/').free//2**20,shutil.disk_usage('D:/').free//2**20)
    message=f'{stage}: available RAM {actual[0]} MiB; available commit {actual[1]} MiB; C: {actual[2]} MiB; D: {actual[3]} MiB'
    if run:
        with (run/'resource-monitor.log').open('a',encoding='utf8') as log:log.write(message+'\n')
    if min(actual[:2])<2048 or actual[2]<2048 or actual[3]<5120:raise RuntimeError('Resource safety stop: '+message)
    return message

def start_services(run,env,support):
    check_resources(run,'before isolated services')
    env['JAVA_TOOL_OPTIONS']='-Xms32m -Xmx512m -XX:ActiveProcessorCount=2 -XX:ReservedCodeCacheSize=64m -XX:+UseSerialGC'
    ai.AI_PORT=18102;ai.AI='http://127.0.0.1:18102'
    processes[:]=ai.start_services(run,env,support);return processes

def regression(run,env,build,data,pg_bin,password):
    check_resources(run,'before native tests')
    settings={key:value for key,value in env.items() if not key.startswith(('AI_','DB_','SPRING_'))}
    cache=priority.ARTIFACTS/'forecast-build-v1/maven-cache'
    agent=cache/'net/bytebuddy/byte-buddy-agent/1.15.11/byte-buddy-agent-1.15.11.jar'
    settings.update(JAVA_TOOL_OPTIONS=f'-Xms32m -Xmx512m -XX:ActiveProcessorCount=2 -XX:ReservedCodeCacheSize=64m -XX:+UseSerialGC -javaagent:{agent}',MAVEN_OPTS='-Xms32m -Xmx512m',E_TEST_PGDATA=str(data),E_TEST_DB_PORT='55502',E_TEST_DB_PASSWORD=password,E_TEST_PG_CLIENT_BIN=str(pg_bin),TEMP=str(run),TMP=str(run))
    tests='RiskPlanningTest,ResourcePlanningTest,AdvancedProcurementTest,OptimizationServiceTest,AssistantPostgresIntegrationTest,AssistantQuestionTest,ForecastServiceTest,ManagementForecastTest,BusinessSimulationTest,FinancialModelsTest,SalesWorkflowPostgresIntegrationTest#confirmsWithAuditedOverridesAndIssuesPartialStockExactlyOnce'
    with (run/'java-regression.log').open('wb') as log:
        proc=subprocess.Popen([shutil.which('mvn.cmd'),'-o',f'-Dmaven.repo.local={cache}','-q','-DforkCount=0',f'-Dtest={tests}','test'],cwd=build/'backend',env=settings,stdout=log,stderr=subprocess.STDOUT,creationflags=priority.WINDOW)
        deadline=monotonic()+300
        try:
            while proc.poll() is None:
                check_resources(run,'native tests running')
                if monotonic()>deadline:raise TimeoutError('Native regression exceeded 300 seconds.')
                try:proc.wait(timeout=5)
                except subprocess.TimeoutExpired:pass
        except BaseException:
            if proc.poll() is None:
                # This PID is the subprocess created immediately above; only its descendants are stopped.
                killer=str(Path('C:/Windows/System32/taskkill.exe'))
                subprocess.run([killer,'/PID',str(proc.pid),'/T'],capture_output=True,timeout=15)
                if proc.poll() is None:subprocess.run([killer,'/PID',str(proc.pid),'/T','/F'],capture_output=True,timeout=15)
                proc.wait(timeout=15)
            raise
    assert proc.returncode==0,run/'java-regression.log';check_resources(run,'native tests complete')

def reference(buying=False):
    terms={'A':dict(price=1,transportPerUnit=0,capacity=500,leadDays=5)} if buying else {}
    return dict(unit='EA',integer=True,openingAvailable=0 if buying else 100,suppliers=[dict(name='A',eligible=True,minimum=0,multiple=1,fixedCost=0)] if buying else [],scenarios=[dict(name=name,probability=p,demand=d,budget=1000,storage=500,horizonDays=30,terms=terms,recourseCapacity=100,recoursePrice=3,shortagePenalty=10,maximumUnmet=0,contributionPerServedUnit=5) for name,p,d in [('Low',.2,80),('Base',.5,100),('High',.3,140)]],fixedOrders=None if buying else {})

def browser_checks(run,env,support,manager,buyer,product,site,question):
    check_resources(run,'before Chrome')
    chrome=priority.launch(run,'chrome',[str(support.CHROME_EXE),'--headless=new','--disable-gpu','--no-sandbox','--disable-background-networking','--no-first-run','--renderer-process-limit=2','--remote-debugging-address=127.0.0.1',f'--remote-debugging-port={priority.CHROME_PORT}',f'--user-data-dir={run/"chrome"}','about:blank'],env)
    browser=None
    try:
        support.wait_http(support.CHROME+'/json/list',chrome,'Chrome');browser=support.Browser()
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False);browser.go('/login');browser.actor(manager,'/operations-research?risk=stress')
        for mode,label,proof in [('stress','Stress-test a plan','30%'),('simulate','Estimate conditional exposure','Conditional simulation'),('robust','Conservative purchase plan','140'),('stochastic','Expected-cost purchase plan','136')]:
            check_resources(run,'Chrome '+mode);browser.button(label,'.decision-objectives');
            if mode=='simulate':browser.expect("Number(document.querySelector('input[name=openingAvailable]')?.value)===100",'Scenario preserved across risk modes')
            browser.button('Load synthetic reference','.ap-form');browser.button('Calculate risk assessment','.ap-form');browser.expect(browser.has(proof,'.risk-results'),mode+' result');browser.js("document.querySelector('.risk-results').scrollIntoView({block:'start'})");priority.shot(browser,run,'risk-'+mode)
        browser.call('Emulation.setDeviceMetricsOverride',width=390,height=844,deviceScaleFactor=1,mobile=True);browser.js("document.querySelector('.sidebar-open .mobile-close')?.click()");browser.expect("document.querySelector('.sidebar').getBoundingClientRect().right<=1",'Navigation closed');browser.expect('document.documentElement.scrollWidth<=innerWidth+1','Responsive width');priority.shot(browser,run,'risk-mobile')
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go('/products/'+product);browser.button('Stockout exposure','body');browser.field('select',site,'.risk-inline .ap-form')
        for i,value in enumerate([800,600,1000]):browser.field(f'input[name=demand-{i}]',str(value),'.risk-inline')
        for i,value in enumerate([.5,.2,.3]):browser.field(f'input[name=probability-{i}]',str(value),'.risk-inline')
        browser.button('Calculate stockout exposure','.risk-inline');browser.expect(browser.has('Conditional shortage probability 30%','.risk-inline .ap-notice'),'Embedded stockout exposure');browser.js("document.querySelector('.risk-inline').scrollIntoView({block:'center'})");priority.shot(browser,run,'risk-product-context')
        browser.go('/operations-research?procurement=rebalance');browser.button('Load synthetic reference','.ap-form');browser.button('Calculate verified plan','.ap-form');browser.expect(browser.has('Suggested transfers','.ap-results'),'Phase 1 result');browser.button('Stress-test these transfers','.ap-results');browser.button('Calculate transfer exposure','.ap-results');browser.expect(browser.has('remaining shortage 30','.ap-results'),'Redistribution exposure');browser.js("Array.from(document.querySelectorAll('.ap-notice')).find(el=>el.innerText.includes('remaining shortage')).scrollIntoView({block:'center'})");priority.shot(browser,run,'risk-redistribution')
        browser.go('/purchase-orders');browser.expect(browser.has('Supplier and purchasing exposure','body'),'Purchasing context')
        browser.go('/what-if');browser.button('Inventory and procurement','.sim-tabs');browser.field('[name=demand]','1000','.sim-card:first-of-type');browser.field('[name=days]','365','.sim-card:first-of-type');browser.field('[name=available]','1000','.sim-card:first-of-type');browser.button('Compare scenarios','.sim-actions');browser.expect(browser.has('Stress-test a business decision','body'),'What-If context');browser.js("Array.from(document.querySelectorAll('a')).find(a=>a.innerText==='Stress-test a business decision').click()");browser.expect("Number(document.querySelector('input[name=openingAvailable]')?.value)===1000",'What-If baseline stock handoff');priority.shot(browser,run,'risk-what-if')
        browser.actor(manager,'/assistant');browser.field('#assistant-question',question,'.assistant-composer');browser.js("document.querySelector('.assistant-composer').requestSubmit()");browser.expect(browser.has('Expected unmet demand','.chat-assistant'),'Assistant grounded result');priority.shot(browser,run,'risk-assistant')
        browser.actor(buyer,'/operations-research?risk=stress');browser.expect(browser.has('assigned roles do not grant access','body'),'Purchasing specialist denial')
        check_resources(run,'Chrome complete')
    finally:
        if browser:browser.socket.close()
        if chrome.poll() is None:chrome.terminate();chrome.wait(timeout=15)

def smoke(run,env,sql,support,password,original):
    if REGRESSION_ONLY:print('Retaining completed API/Chrome evidence; native regression only.',flush=True);return
    check_resources(run,'before authenticated API');api=support.http.api
    def login(email):return api('POST','/auth/login',body={'email':email,'password':password})[1]
    manager,buyer,admin=(login(email) for email in (fixtures.MANAGER,fixtures.BUYER,fixtures.DEMO_ADMIN));m,b,a=(v['accessToken'] for v in (manager,buyer,admin));before=footprint.fingerprint(sql)
    def post(path,body,token=m,expected=(200,)):return api('POST',BASE+path,token,body,expected=expected)[1]
    p=reference();stress=post('stress',p);assert stress['exact']['expectedDemand']==108 and stress['exact']['shortageProbability']==.3 and stress['exact']['expectedUnmet']==12
    sim=post('simulate',dict(plan=p,count=10000,seed=42));assert sim==post('simulate',dict(plan=p,count=10000,seed=42));assert abs(sim['demand']['mean']-108)<2 and sim['demand']['median']==100 and sim['demand']['p05']==80 and sim['demand']['p95']==140
    buying=reference(True);robust=post('robust',buying);assert robust['solver']['status']=='OPTIMAL' and robust['orders']['A']==140 and robust['solver']['objective']==140 and robust['baseProtectionCost']==60
    stochastic=post('stochastic',buying);assert stochastic['orders']['A']==100 and stochastic['solver']['objective']==136 and stochastic['assessment']['outcomes'][2]['recourse']==40
    invalid=p|{'scenarios':[row|{'probability':.1} for row in p['scenarios']]};post('simulate',dict(plan=invalid,count=10000,seed=42),m,(400,))
    for token in (b,a):post('stress',p,token,(403,));post('robust',buying,token,(403,))
    post('simulate',dict(plan=p,count=20001,seed=42),m,(400,))
    options=api('GET','/api/v1/inventory/forecast/options',m)[1];products={row['sku']:row['id'] for row in options['products']};product=products['FX2-STABLE'];site=sql("SELECT id FROM warehouses WHERE code='CAI'");sparse=products['DM-0008']
    actual=p|{'scenarios':[row|{'demand':1000 if i==2 else 800} for i,row in enumerate(p['scenarios'])]};erp=post('erp-stress',dict(productId=product,warehouseId=site,plan=actual));assert erp['plan']['openingAvailable']==893 and erp['stress']['exact']['expectedUnmet']==32.1
    post('erp-stress',dict(productId=product,warehouseId=str(uuid4()),plan=actual),m,(400,))
    erpsim=post('erp-simulate',dict(productId=product,warehouseId=site,simulation=dict(plan=actual,count=10000,seed=42)));assert erpsim['simulation']['exact']['expectedUnmet']==32.1
    to=date.fromisoformat(options['latestHistoryDate']);f={'productId':product,'warehouseId':site,'from':str(to-timedelta(days=89)),'to':str(to),'frequency':'DAILY','horizon':30}
    forecast_input=dict(forecast=f,plan=p,demandFactors=[.8,1,1.2]);forecast=post('forecast-stress',forecast_input);assert forecast['eligible'] and forecast['plan']['openingAvailable']==893
    direct=api('POST','/api/v1/inventory/forecast',m,f)[1];assert forecast['forecast']['result']['total']==direct['result']['total'];assert abs(forecast['plan']['scenarios'][1]['demand']-direct['result']['total'])<.000001
    fsim=post('forecast-simulate',dict(input=forecast_input,count=1000,seed=42));assert fsim['eligible'] and fsim['simulation']['count']==1000
    limited=post('forecast-stress',forecast_input|{'forecast':f|{'productId':sparse}});assert not limited['eligible'] and limited['stress'] is None
    base=dict(unit='EA',integer=True,sites=[dict(name='A',available=100,demand=20,authorizedIncoming=0,buffer=30),dict(name='B',available=5,demand=80,authorizedIncoming=10,buffer=5)],lanes=[dict(source='A',destination='B',cost=2,capacity=40)])
    transfers=post('redistribution',dict(base=base,fixedTransfers=None,scenarios=[dict(name='Base',demand={'A':20,'B':80},laneCapacityFactor=1,transportCostFactor=1),dict(name='Adverse',demand={'A':40,'B':100},laneCapacityFactor=.5,transportCostFactor=1.25)]));assert transfers['outcomes'][0]['projectedShortage']==30 and transfers['outcomes'][1]['sourceBufferViolated'] and transfers['outcomes'][1]['routeCapacityViolated']
    def ask(question,token=m):
        base='/api/v1/assistant/conversations';chat=api('POST',base,token,expected=(201,))[1]['id'];reply=api('POST',f'{base}/{chat}/messages',token,{'text':question,'requestId':str(uuid4())})[1];assert reply['error'] is None;return reply['history']['messages'][-1]
    compact=p|{'scenarios':[{k:v for k,v in row.items() if k not in ('recourseCapacity','recoursePrice','shortagePenalty','maximumUnmet')} for row in p['scenarios']]}
    question='solve risk stress '+json.dumps(compact,separators=(',',':'));reply=ask(question);metrics={row['name']:row['value'] for row in reply['metrics']};assert metrics['Expected demand']==108 and metrics['Expected unmet demand']==12 and metrics['Shortage probability']==30
    arabic=ask('\u062a\u062d\u0644\u064a\u0644 \u0627\u0644\u0645\u062e\u0627\u0637\u0631 product:FX2-STABLE');assert arabic['analysis']['status']=='ASSUMPTIONS_REQUIRED'
    arabic_plan=compact|{'scenarios':[row|{'name':'\u0628\u062f\u064a\u0644 '+str(i)} for i,row in enumerate(compact['scenarios'])]};arabic_solved=ask('solve risk stress '+json.dumps(arabic_plan,separators=(',',':'),ensure_ascii=False));assert any(row['name']=='Expected unmet demand' and row['value']==12 for row in arabic_solved['metrics'])
    data=dict(stress=stress,simulation=sim,robust=robust,stochastic=stochastic,erp=erp,erpSimulation=erpsim,forecast=forecast,forecastSimulation=fsim,limited=limited,redistribution=transfers,assistant=reply,arabic=arabic,arabicSolved=arabic_solved)
    (run/'risk-results.json').write_text(json.dumps(data,indent=2,ensure_ascii=False),encoding='utf8');check_resources(run,'API passed')
    browser_checks(run,env,support,manager,buyer,product,site,question)
    processes[0].terminate();processes[0].wait(timeout=15);fallback=ask(question);assert fallback['responseSource']=='local' and any(row['value']==108 for row in fallback['metrics']);post('forecast-stress',forecast_input,m,(503,));assert post('stress',p)['exact']['expectedDemand']==108
    assert footprint.fingerprint(sql)==before;data['fallback']=fallback;(run/'risk-results.json').write_text(json.dumps(data,indent=2,ensure_ascii=False),encoding='utf8');check_resources(run,'API and Chrome complete')
    print('PASS risk exact cases, simulation, robust/stochastic, ERP/forecast, bilingual Assistant, Chrome, outage and unchanged ERP fingerprint.',flush=True)

if __name__=='__main__':
    print(check_resources(),flush=True)
    assert '--fresh' in sys.argv
    if REGRESSION_ONLY:
        assert '--regression' in sys.argv and '--preview' not in sys.argv;sys.argv.remove('--regression-only')
    priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55502,18902,15902,19902
    priority.API,priority.UI='http://127.0.0.1:18902','http://127.0.0.1:15902'
    with socket.socket() as listener:listener.bind(('127.0.0.1',18102))
    try:priority.main(sys.modules[__name__])
    except KeyboardInterrupt:pass
