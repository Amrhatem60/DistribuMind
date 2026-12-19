"""Disposable Stage 1 preview and bilingual acceptance using the accepted backend."""
import json
import socket
import sys
from uuid import uuid4
import risk_uncertainty_acceptance as risk
import or_workspace as priority
import ai_acceptance as ai
import forecast_acceptance as footprint
import forecast_v2_acceptance as fixtures
from phase_e import SUPER

RUN_PREFIX='bilingual-v1-'
BUILD_POINTER='bilingual-build.txt'
ADDITIONAL_VERSIONS=(44,45,46)
MOCK_OTP=False
restore_disposable=risk.restore_disposable
check_legacy_login=risk.check_legacy_login
add_fixtures=risk.add_fixtures
populate_preview=risk.populate_preview
preview_instructions=risk.preview_instructions
configure_environment=risk.configure_environment
check_resources=risk.check_resources

def otp_smoke(run,env,sql,support,password,original):
    before=footprint.fingerprint(sql)
    chrome=priority.launch(run,'chrome',[str(support.CHROME_EXE),'--headless=new','--disable-gpu','--no-sandbox','--disable-background-networking','--no-first-run','--renderer-process-limit=2','--remote-debugging-address=127.0.0.1',f'--remote-debugging-port={priority.CHROME_PORT}',f'--user-data-dir={run/"chrome"}','about:blank'],env)
    browser=None
    try:
        support.wait_http(support.CHROME+'/json/list',chrome,'Chrome');browser=support.Browser()
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go('/login');browser.expect("Boolean(document.querySelector('input[name=identifier]'))",'Mock OTP form')
        browser.field('input[name=identifier]',fixtures.MANAGER,'body');browser.button('العربية','.language-switcher')
        browser.expect("document.documentElement.dir==='rtl'",'Arabic OTP form')
        priority.shot(browser,run,'mock-otp-ar-desktop')
        browser.js("document.querySelector('form').requestSubmit()")
        browser.expect("Boolean(document.querySelector('.phase-e-mock-code strong'))",'Isolated challenge issued')
        code=browser.js("document.querySelector('.phase-e-mock-code strong').textContent.trim()")
        browser.field('input[name=code]',code.translate(str.maketrans('0123456789','٠١٢٣٤٥٦٧٨٩')),'body')
        browser.expect(f"document.querySelector('input[name=code]').value==={json.dumps(code)}",'Arabic digits normalized for canonical OTP')
        browser.js("document.querySelector('form').requestSubmit()")
        browser.expect("Boolean(document.querySelector('.sidebar')) && document.documentElement.lang==='ar-EG'",'Authenticated Arabic OTP login')
        browser.go('/products');browser.expect(browser.has('المنتجات','h1'),'RTL authenticated product list')
    finally:
        if browser:browser.socket.close()
        if chrome.poll() is None:chrome.terminate();chrome.wait(timeout=15)
    assert footprint.fingerprint(sql)==before
    print('PASS isolated Mock OTP, Arabic digit input, authenticated RTL and ERP fingerprint',flush=True)

def start_services(run,env,support):
    check_resources(run,'before services')
    env['JAVA_TOOL_OPTIONS']='-Xms32m -Xmx512m -XX:ActiveProcessorCount=2 -XX:+UseSerialGC'
    ai.AI_PORT=18103;ai.AI='http://127.0.0.1:18103'
    return ai.start_services(run,env,support)

def smoke(run,env,sql,support,password,original):
    api=support.http.api
    def login(email):return api('POST','/auth/login',body={'email':email,'password':password})[1]
    manager=login(fixtures.MANAGER);buyer=login(fixtures.BUYER);admin=login(fixtures.DEMO_ADMIN)
    extra=[]
    for role,routes in [('FINANCE',['invoices','payments','profitability']),('WAREHOUSE',['inventory','goods-receipts']),('SALES_REP',['customers','sales-orders']),('DELIVERY',['deliveries']),('DELIVERY_COORDINATOR',['deliveries','vehicles']),('SUPER_ADMIN',['users','roles'])]:
        email=sql(f"SELECT u.email FROM users u JOIN user_roles ur ON ur.user_id=u.id JOIN roles r ON r.id=ur.role_id WHERE r.name='{role}' AND u.is_active ORDER BY u.email LIMIT 1")
        if email:
            sql(f"UPDATE users SET password_hash=crypt('{password}',gen_salt('bf')) WHERE email='{email.replace(chr(39),chr(39)*2)}'")
            try:extra.append((login(email),role,routes))
            except Exception:print('Role login unavailable:',role,flush=True)
        else:print('Role fixture unavailable:',role,flush=True)
    before=footprint.fingerprint(sql)
    finance=sql("""SELECT invoice_number,total_amount,issue_date,due_date,status,
      COALESCE((SELECT sum(line_total) FROM invoice_items WHERE invoice_id=i.id),0),
      COALESCE((SELECT sum(a.allocated_amount) FROM sales_ar_payment_totals a JOIN payments p ON p.id=a.payment_id WHERE a.invoice_id=i.id AND p.status='RECORDED'),0),
      COALESCE((SELECT sum(applied) FROM sales_ar_credit_totals WHERE invoice_id=i.id),0)
      FROM invoices i WHERE issue_date BETWEEN '2026-12-01' AND '2026-12-14' ORDER BY invoice_number""")
    (run/'finance-readonly.txt').write_text(finance,encoding='utf8')
    base='/api/v1/assistant/conversations';token=manager['accessToken']
    profitability=api('GET','/api/v1/analytics/profitability?from=2026-12-01&to=2026-12-14',token)[1]
    (run/'profitability.json').write_text(json.dumps(profitability,ensure_ascii=False,indent=2),encoding='utf8')
    chat=api('POST',base,token,expected=(201,))[1]['id']
    question='ايه المنتجات اللي خلصت من المخازن ومحتاج أتصرف فيها؟'
    reply=api('POST',f'{base}/{chat}/messages',token,{'text':question,'requestId':str(uuid4())})[1]
    (run/'assistant-egyptian.json').write_text(json.dumps(reply,ensure_ascii=False,indent=2),encoding='utf8')
    chrome=priority.launch(run,'chrome',[str(support.CHROME_EXE),'--headless=new','--disable-gpu','--no-sandbox','--disable-background-networking','--no-first-run','--renderer-process-limit=2','--remote-debugging-address=127.0.0.1',f'--remote-debugging-port={priority.CHROME_PORT}',f'--user-data-dir={run/"chrome"}','about:blank'],env)
    browser=None
    findings=[]
    try:
        support.wait_http(support.CHROME+'/json/list',chrome,'Chrome');browser=support.Browser()
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go('/login');browser.expect("Boolean(document.querySelector('input[name=email]'))",'Legacy login form')
        browser.field('input[name=email]',fixtures.MANAGER,'body')
        browser.button('العربية','.language-switcher');browser.expect("document.documentElement.lang==='ar-EG' && document.documentElement.dir==='rtl'",'Arabic login')
        browser.expect(f"document.querySelector('input[name=email]').value==={json.dumps(fixtures.MANAGER)}",'Login draft retained')
        priority.shot(browser,run,'login-ar-desktop');browser.button('English','.language-switcher')
        browser.field('input[name=password]',password,'body');browser.js("document.querySelector('form').requestSubmit()")
        browser.expect("Boolean(document.querySelector('.sidebar'))",'Actual password login')
        browser.go('/products');browser.expect(browser.has('Products','h1'),'English product list');priority.shot(browser,run,'products-en-desktop')
        browser.button('العربية','.language-switcher');browser.expect("document.documentElement.dir==='rtl' && location.pathname==='/products'",'RTL without route loss')
        browser.expect("Math.abs(document.querySelector('.sidebar').getBoundingClientRect().right-document.documentElement.clientWidth)<=1 || Math.abs(document.querySelector('.sidebar').getBoundingClientRect().right-innerWidth)<=1",'RTL sidebar');browser.expect(browser.has('المنتجات','h1'),'Arabic title');priority.shot(browser,run,'products-ar-desktop')
        browser.go('/products');browser.expect("document.documentElement.lang==='ar-EG'",'Persisted locale')
        browser.call('Emulation.setDeviceMetricsOverride',width=390,height=844,deviceScaleFactor=1,mobile=True)
        browser.expect("document.querySelector('.sidebar').getBoundingClientRect().left>=innerWidth-1",'RTL mobile sidebar closed')
        browser.expect('document.documentElement.scrollWidth<=innerWidth+1','RTL mobile viewport');priority.shot(browser,run,'products-ar-mobile')
        browser.button('English','.language-switcher');browser.expect("document.querySelector('.sidebar').getBoundingClientRect().right<=1",'LTR mobile sidebar closed');priority.shot(browser,run,'products-en-mobile')
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        for session,role,routes in [(manager,'MANAGER',['dashboard','assistant','products','products/units','categories','suppliers','customers','warehouses','purchase-orders','goods-receipts','inventory','inventory/stock-health','price-lists','sales-orders','fulfilment','invoices','payments','deliveries','vehicles','returns','analytics/intelligence','demand-planning','profitability','what-if','operations-research','audit-log','notifications']), (admin,'ADMIN',['users','roles','notification-management']), *extra, (buyer,'PURCHASING',['purchase-orders','demand-planning','operations-research'])]:
            for route in routes:
                check_resources(run,'route '+route);browser.actor(session,'/'+route)
                browser.expect("Boolean(document.querySelector('.sidebar')) && Boolean(document.querySelector('h1, [role=alert]'))",'Route '+route)
                headings=browser.js("Array.from(document.querySelectorAll('h1')).map(e=>e.innerText)")
                findings.append(dict(role=role,route=route,headings=headings,denied=browser.js(browser.has('assigned roles do not grant access','body'))))
        browser.expect(browser.has('assigned roles do not grant access','body'),'Purchasing specialist denial')
        browser.actor(admin,'/notification-management');browser.field('input[maxlength="120"]','Draft DM-INV-0013','body');browser.button('العربية','.language-switcher')
        browser.expect("document.querySelector('input[maxlength=\"120\"]').value==='Draft DM-INV-0013' && location.pathname==='/notification-management'",'Unsaved notification preserved');priority.shot(browser,run,'notification-ar-desktop')
    finally:
        (run/'route-audit.json').write_text(json.dumps(findings,ensure_ascii=False,indent=2),encoding='utf8')
        if browser:browser.socket.close()
        if chrome.poll() is None:chrome.terminate();chrome.wait(timeout=15)
    assert footprint.fingerprint(sql)==before
    print('PASS bilingual preview, authenticated layout, persistence, draft, role routes and ERP fingerprint',flush=True)

if __name__=='__main__':
    print(check_resources(),flush=True)
    assert '--fresh' in sys.argv
    if '--otp' in sys.argv:
        sys.argv.remove('--otp');MOCK_OTP=True;RUN_PREFIX='bilingual-otp-';BUILD_POINTER='bilingual-otp-build.txt';smoke=otp_smoke
        priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55489,18889,15889,19889
    else:
        priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55503,18903,15903,19903
    priority.API,priority.UI=f'http://127.0.0.1:{priority.API_PORT}',f'http://127.0.0.1:{priority.UI_PORT}'
    with socket.socket() as listener:listener.bind(('127.0.0.1',18103))
    try:priority.main(sys.modules[__name__])
    except KeyboardInterrupt:pass
