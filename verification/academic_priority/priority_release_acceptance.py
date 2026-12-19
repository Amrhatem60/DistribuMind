"""Compact release gate against a guarded disposable academic restore."""
import json,shutil,socket,subprocess,sys
from datetime import date,timedelta
from pathlib import Path
from time import monotonic,sleep
from uuid import uuid4
import bilingual_foundation_acceptance as foundation
import risk_uncertainty_acceptance as risk
import forecast_acceptance as footprint
import forecast_v2_acceptance as fixtures
import or_workspace as priority
import ai_acceptance as ai

BUILD_POINTER='core-erp-build.txt'
RUN_PREFIX='priority-release-'
ADDITIONAL_VERSIONS=(44,45,46)
MOCK_OTP=False
NATIVE_ONLY='--native-only' in sys.argv
STOP_APP_BEFORE_REGRESSION=True
restore_disposable=foundation.restore_disposable
check_legacy_login=foundation.check_legacy_login
add_fixtures=foundation.add_fixtures
populate_preview=foundation.populate_preview
preview_instructions=foundation.preview_instructions
configure_environment=foundation.configure_environment
check_resources=risk.check_resources

def start_services(run,env,support):
    check_resources(run,'before isolated services')
    env['JAVA_TOOL_OPTIONS']='-Xms32m -Xmx512m -XX:ActiveProcessorCount=2 -XX:ReservedCodeCacheSize=64m -XX:+UseSerialGC'
    ai.AI_PORT=18105;ai.AI='http://127.0.0.1:18105'
    return ai.start_services(run,env,support)

def smoke(run,env,sql,support,password,original):
    if NATIVE_ONLY:
        print('Retaining completed API and Chrome acceptance; native regression only',flush=True);return
    foundation.smoke(run,env,sql,support,password,original)
    api=support.http.api
    manager,buyer=[api('POST','/auth/login',body={'email':email,'password':password})[1] for email in (fixtures.MANAGER,fixtures.BUYER)]
    token=manager['accessToken'];before=footprint.fingerprint(sql)
    invoice_id=sql("SELECT id FROM invoices WHERE invoice_number='DM-INV-0013'")
    snapshot_hash=sql(f"SELECT md5(snapshot::text) FROM invoice_documents WHERE invoice_id='{invoice_id}'")
    detail=api('GET','/api/v1/invoices/'+invoice_id,token)[1]['invoice']
    assert [detail[k] for k in ('total','allocated','approvedCredits','outstanding')]==[642,321,43,278]
    document=api('GET','/api/v1/invoices/'+invoice_id+'/document',token)[1]
    assert [document['settlement'][k] for k in ('allocated','approvedCredits','outstanding')]==[321,43,278]
    future=[]
    for number in ('DM-INV-0015','DM-INV-0019','DM-INV-0023'):
        iid=sql(f"SELECT id FROM invoices WHERE invoice_number='{number}'")
        row=api('GET','/api/v1/invoices/'+iid,token)[1]['invoice'];assert row['status']=='OVERDUE' and not row['overdue'] and row['effectiveStatus']=='PARTIALLY_PAID'
        assert api('GET','/api/v1/invoices/'+iid+'/document',token)[1]['status']==row['effectiveStatus'];future.append(row)
    api('GET','/api/v1/invoices/'+invoice_id,buyer['accessToken'],expected=(403,))
    report=api('GET','/api/v1/analytics/intelligence?from=2026-12-01&to=2026-12-14',token)[1]
    profitability=json.loads((run/'profitability.json').read_text(encoding='utf8'));assert profitability['headerLineDifference']==3782 and profitability['grossAfterPostedReturns']==14784
    counts={row['status'].replace('_',' '):row['balances'] for row in report['inventory']['health']}
    reply=json.loads((run/'assistant-egyptian.json').read_text(encoding='utf8'))['history']['messages'][-1]
    metrics={row['name']:row['value'] for row in reply['metrics']}
    assert reply['responseSource']=='local' and metrics['OUT OF STOCK']==counts['OUT OF STOCK'] and metrics['LOW STOCK']==counts['LOW STOCK']
    assert any('DM-' in row['name'] for row in reply['metrics'])
    options=api('GET','/api/v1/inventory/forecast/options',token)[1];product=next(row['id'] for row in options['products'] if row['sku']=='FX2-STABLE');site=sql("SELECT id FROM warehouses WHERE code='CAI'")
    end=date.fromisoformat(options['latestHistoryDate']);request=dict(productId=product,warehouseId=site,from_=str(end-timedelta(days=89)),to=str(end),frequency='DAILY',horizon=30);request['from']=request.pop('from_')
    forecast=api('POST','/api/v1/inventory/forecast',token,request)[1];assert forecast['result']['status']=='FORECAST' and forecast['result']['total']>0
    stress=api('POST','/api/v1/optimization/risk/stress',token,risk.reference())[1];assert stress['exact']['expectedUnmet']==12 and stress['exact']['shortageProbability']==.3
    (run/'release-facts.json').write_text(json.dumps(dict(invoice=detail,future=future,stock=metrics,profitability=profitability,forecast=forecast['result']['total'],stress=stress['exact']),ensure_ascii=False,indent=2),encoding='utf8')
    print('PASS invoice reconciliation, current overdue classification, authorization, Egyptian Arabic grounded local stock, forecast and risk references',flush=True)
    check_resources(run,'before focused Chrome')
    browser_checks(run,env,sql,support,manager,buyer,product,site,end)
    assert footprint.fingerprint(sql)==before and sql(f"SELECT md5(snapshot::text) FROM invoice_documents WHERE invoice_id='{invoice_id}'")==snapshot_hash
    print('PASS read-only ERP and immutable invoice fingerprint',flush=True)

def browser_checks(run,env,sql,support,manager,buyer,product,site,end):
    from pypdf import PdfReader
    from invoice_acceptance import download
    chrome=priority.launch(run,'release-chrome',[str(support.CHROME_EXE),'--headless=new','--disable-gpu','--no-sandbox','--disable-background-networking','--no-first-run','--renderer-process-limit=2','--remote-debugging-address=127.0.0.1',f'--remote-debugging-port={priority.CHROME_PORT}',f'--user-data-dir={run/"release-chrome"}','about:blank'],env)
    browser=None
    try:
        support.wait_http(support.CHROME+'/json/list',chrome,'Chrome');browser=support.Browser()
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False);browser.go('/login');browser.actor(manager,'/invoices')
        for page in range(6):
            browser.expect("Boolean(document.querySelector('.data-table tbody tr button'))",'Invoice table loaded')
            if browser.js(browser.has('DM-INV-0013','.data-table')):break
            browser.button('Next','.table-footer')
        browser.button('View','.data-table tbody tr','DM-INV-0013');browser.expect(browser.has('Invoice settlement summary','dialog'),'Settlement summary visible');priority.shot(browser,run,'invoice-reconciliation')
        browser.button('Preview printable invoice','dialog');english=download(browser,run,'DM-INV-0013');sleep(1);priority.shot(browser,run,'invoice-pdf-en')
        browser.field('select','ar-EG','.invoice-preview');browser.expect("Boolean(document.querySelector('.invoice-preview a[download$=\"-ar.pdf\"]'))",'Arabic PDF regenerated');arabic=download(browser,run,'DM-INV-0013-ar');sleep(1);priority.shot(browser,run,'invoice-pdf-ar')
        for path in (english,arabic):
            reader=PdfReader(path);text=' '.join(page.extract_text() or '' for page in reader.pages)
            assert all(f'{value}.00' in text for value in (642,321,43,278)),path
            assert abs(float(reader.pages[0].mediabox.width)-595.28)<.2 and abs(float(reader.pages[0].mediabox.height)-841.89)<.2
        assert sum(len(page.images) for page in PdfReader(arabic).pages)>0
        browser.go('/products/'+product);browser.expect(browser.has('Warehouse stock','body'),'Product warehouse details');browser.button('العربية','.language-switcher');browser.expect("document.documentElement.dir==='rtl'",'Arabic product details');priority.shot(browser,run,'product-details-ar')
        browser.call('Emulation.setDeviceMetricsOverride',width=390,height=844,deviceScaleFactor=1,mobile=True);browser.expect('document.documentElement.scrollWidth<=innerWidth+1','Mobile product details');priority.shot(browser,run,'product-details-mobile-ar')
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False);browser.button('English','.language-switcher');browser.go('/demand-planning');browser.field('[name=productId]',product,'.forecast-config');browser.field('[name=warehouseId]',site,'.forecast-config');browser.field('[name=from]',str(end-timedelta(days=89)),'.forecast-config');browser.field('[name=horizon]','30','.forecast-config');browser.button('Generate forecast','.forecast-config');browser.expect(browser.has('Projected shortage','[role=tabpanel]'),'Forecast stock summary');priority.shot(browser,run,'forecast-reference')
        browser.actor(buyer,'/purchase-orders');browser.button('New purchase order','.heading-actions');browser.expect("Boolean(document.querySelector('dialog select[name=supplierId]'))",'Purchasing draft form')
        supplier=browser.js("document.querySelector('dialog select[name=supplierId] option:nth-child(2)').value")
        browser.field('select[name=supplierId]',supplier,'dialog');browser.field('select[name^=product-]',product,'dialog');browser.field('input[name^=quantity-]','3','dialog');browser.button('العربية','.language-switcher');browser.expect("document.querySelector('dialog input[name^=quantity-]').value==='3' && document.querySelector('dialog select[name=supplierId]').value==="+json.dumps(supplier),'Purchasing draft preserved across locale');priority.shot(browser,run,'purchasing-draft-ar')
        browser.go('/goods-receipts');browser.expect("Boolean(document.querySelector('table.data-table'))",'Receiving records open')
        browser.go('/inventory');browser.expect("Boolean(document.querySelector('table.data-table'))",'Inventory records open')
        browser.actor(manager,'/sales-orders');browser.expect("Boolean(document.querySelector('table.data-table'))",'Sales records open')
        print('PASS bilingual PDF downloads, invoice detail, product/mobile, forecast chart, purchasing draft persistence and operational routes',flush=True)
    finally:
        if browser:browser.socket.close()
        if chrome.poll() is None:chrome.terminate();chrome.wait(timeout=15)

def regression(run,env,build,data,pg_bin,password):
    check_resources(run,'before native regression')
    settings={k:v for k,v in env.items() if not k.startswith(('AI_','DB_','SPRING_'))}
    cache=priority.ARTIFACTS/'forecast-build-v1/maven-cache'
    agent=cache/'net/bytebuddy/byte-buddy-agent/1.15.11/byte-buddy-agent-1.15.11.jar'
    settings.update(JAVA_TOOL_OPTIONS=f'-Xms32m -Xmx512m -XX:ActiveProcessorCount=2 -XX:ReservedCodeCacheSize=64m -XX:+UseSerialGC -javaagent:{agent}',MAVEN_OPTS='-Xms32m -Xmx512m',E_TEST_PGDATA=str(data),E_TEST_DB_PORT='55505',E_TEST_DB_PASSWORD=password,E_TEST_PG_CLIENT_BIN=str(pg_bin),TEMP=str(run),TMP=str(run))
    tests='InvoiceEffectiveStatusTest,AssistantQuestionTest,AssistantPostgresIntegrationTest,FinancialModelsTest,SalesWorkflowPostgresIntegrationTest#confirmsWithAuditedOverridesAndIssuesPartialStockExactlyOnce+settlementsLeaveUnappliedFundsAndSerializeCompetingAllocations+originalCostAndDamagedCustodyRemainSeparateFromExcessCredit,GoodsReceiptConcurrencyIntegrationTest'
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
                subprocess.run([str(Path('C:/Windows/System32/taskkill.exe')),'/PID',str(proc.pid),'/T'],capture_output=True,timeout=15)
                proc.wait(timeout=15)
            raise
    assert proc.returncode==0,run/'java-regression.log'
    print('PASS native targeted regression',flush=True)

if __name__=='__main__':
    print(check_resources(),flush=True);assert '--fresh' in sys.argv
    if NATIVE_ONLY:
        assert '--regression' in sys.argv and '--preview' not in sys.argv;sys.argv.remove('--native-only')
    priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55505,18905,15905,19905
    priority.API,priority.UI='http://127.0.0.1:18905','http://127.0.0.1:15905'
    with socket.socket() as listener:listener.bind(('127.0.0.1',18105))
    try:priority.main(sys.modules[__name__])
    except KeyboardInterrupt:pass
