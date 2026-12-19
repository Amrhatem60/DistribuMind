"""Isolated Corporate Premium presentation acceptance; reuse accepted business fixtures."""
import json
import socket
import sys
from datetime import date, timedelta
import bilingual_foundation_acceptance as foundation
import risk_uncertainty_acceptance as risk
import or_workspace as priority
import ai_acceptance as ai
import forecast_acceptance as footprint
import forecast_v2_acceptance as fixtures

RUN_PREFIX='corporate-v2-'
BUILD_POINTER='corporate-build.txt'
ADDITIONAL_VERSIONS=(44,45,46)
MOCK_OTP=False
RETAIN_FOUNDATION='--retain-foundation' in sys.argv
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
    ai.AI_PORT=18104;ai.AI='http://127.0.0.1:18104'
    risk.processes[:]=ai.start_services(run,env,support)
    return risk.processes

def presentation_checks(run,env,sql,support,password):
    before=footprint.fingerprint(sql)
    api=support.http.api
    manager=api('POST','/auth/login',body={'email':fixtures.MANAGER,'password':password})[1]
    token=manager['accessToken']
    period='?from=2026-12-01&to=2026-12-14'
    financial={route:api('GET','/api/v1/analytics/'+route+period,token)[1] for route in ('dashboard','intelligence','profitability')}
    assert financial['dashboard']['invoicedSales']==financial['intelligence']['sales']['current']['billed']==25922
    assert financial['profitability']['headerLineDifference']==3782 and financial['profitability']['grossAfterPostedReturns']==14784
    (run/'financial-reconciliation.json').write_text(json.dumps(financial,ensure_ascii=False,indent=2),encoding='utf8')
    options=api('GET','/api/v1/inventory/forecast/options',token)[1]
    product=next(row['id'] for row in options['products'] if row['sku']=='FX2-STABLE')
    site=sql("SELECT id FROM warehouses WHERE code='CAI'")
    end=date.fromisoformat(options['latestHistoryDate'])
    chrome=priority.launch(run,'presentation-chrome',[str(support.CHROME_EXE),'--headless=new','--disable-gpu','--no-sandbox','--disable-background-networking','--no-first-run','--renderer-process-limit=2','--remote-debugging-address=127.0.0.1',f'--remote-debugging-port={priority.CHROME_PORT}',f'--user-data-dir={run/"presentation-chrome"}','about:blank'],env)
    browser=None
    checks=[]
    try:
        support.wait_http(support.CHROME+'/json/list',chrome,'Chrome');browser=support.Browser()
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.go('/login');browser.actor(manager,'/products');browser.expect(browser.has('Products','h1'),'Product list')
        browser.call('Page.bringToFront');browser.call('Emulation.setFocusEmulationEnabled',enabled=True)
        browser.js("document.querySelector('.sidebar-collapse').focus()")
        browser.expect("document.activeElement===document.querySelector('.sidebar-collapse')",'Sidebar toggle focused')
        browser.call('Input.dispatchKeyEvent',type='keyDown',key=' ',code='Space',text=' ',windowsVirtualKeyCode=32)
        browser.call('Input.dispatchKeyEvent',type='keyUp',key=' ',code='Space',windowsVirtualKeyCode=32)
        browser.expect("document.querySelector('.app-shell').classList.contains('sidebar-collapsed')",'Keyboard sidebar collapse')
        browser.js("document.querySelector('.sidebar-collapse').click()")
        browser.expect("!document.querySelector('.app-shell').classList.contains('sidebar-collapsed')",'Sidebar expanded')
        browser.button('Add record','.heading-actions');browser.expect("Boolean(document.querySelector('[role=dialog] input[name=name]'))",'Product dialog ready')
        browser.field('input[name=name]','Unsubmitted corporate draft','[role=dialog]');browser.button('العربية','.language-switcher')
        browser.expect("document.querySelector('[role=dialog] input[name=name]').value==='Unsubmitted corporate draft'",'Unsubmitted record retained')
        priority.shot(browser,run,'product-dialog-ar-desktop')
        browser.button('English','.language-switcher')
        browser.js("document.querySelector('[role=dialog] input[name=name]').focus()")
        browser.call('Input.dispatchKeyEvent',type='keyDown',key='Escape',code='Escape',windowsVirtualKeyCode=27)
        browser.call('Input.dispatchKeyEvent',type='keyUp',key='Escape',code='Escape',windowsVirtualKeyCode=27)
        browser.expect("!document.querySelector('[role=dialog]') && document.activeElement===document.querySelector('.heading-actions button.primary-button')",'Escape closes unsaved dialog and restores focus')
        browser.js("document.querySelector('.heading-actions button.primary-button').focus()")
        browser.call('Input.dispatchKeyEvent',type='keyDown',key='Tab',code='Tab',windowsVirtualKeyCode=9)
        browser.call('Input.dispatchKeyEvent',type='keyUp',key='Tab',code='Tab',windowsVirtualKeyCode=9)
        browser.expect("document.activeElement.matches(':focus-visible') && getComputedStyle(document.activeElement).outlineStyle!=='none'",'Visible keyboard focus')
        checks.append('Keyboard collapse, visible focus, dialog Escape and language-preserved draft')
        for route,selector in [('dashboard','.exec-summary'),('analytics/intelligence','.bi-metrics'),('profitability','.module-summary'),('purchase-orders','.data-table tbody tr'),('inventory','.data-table tbody tr'),('invoices','.data-table tbody tr'),('what-if','.sim-workspace'),('operations-research','.decision-objectives')]:
            check_resources(run,route);browser.go('/'+route);browser.expect(f"Boolean(document.querySelector({json.dumps(selector)}))",route+' content')
            browser.expect('document.documentElement.scrollWidth<=innerWidth+1',route+' desktop width')
            name=route.replace('/','-');priority.shot(browser,run,name+'-en-desktop')
            browser.button('العربية','.language-switcher');browser.expect("document.documentElement.dir==='rtl'",route+' RTL')
            browser.expect('document.documentElement.scrollWidth<=innerWidth+1',route+' RTL width');priority.shot(browser,run,name+'-ar-desktop')
            browser.button('English','.language-switcher');checks.append(route+' both languages desktop')
        browser.go('/demand-planning');browser.field('[name=productId]',product,'.forecast-config');browser.field('[name=warehouseId]',site,'.forecast-config');browser.field('[name=from]',str(end-timedelta(days=89)),'.forecast-config');browser.field('[name=horizon]','30','.forecast-config')
        browser.button('Generate forecast','.forecast-config');browser.expect("Boolean(document.querySelector('.forecast-chart svg.recharts-surface'))",'Forecast chart rendered')
        browser.js("document.querySelector('.forecast-chart').scrollIntoView({block:'center'})");priority.shot(browser,run,'forecast-en-desktop')
        browser.button('العربية','.language-switcher');browser.expect("document.documentElement.dir==='rtl' && !!document.querySelector('.forecast-chart svg.recharts-surface')",'Forecast retained across language switch');priority.shot(browser,run,'forecast-ar-desktop')
        for width,height,name in [(820,1180,'tablet'),(390,844,'mobile')]:
            browser.call('Emulation.setDeviceMetricsOverride',width=width,height=height,deviceScaleFactor=1,mobile=True)
            for route,selector in [('dashboard','.exec-summary'),('analytics/intelligence','.bi-metrics'),('products','.module-panel'),('what-if','.sim-workspace')]:
                browser.go('/'+route);browser.expect(f"Boolean(document.querySelector({json.dumps(selector)}))",route+' responsive content')
                browser.expect('document.documentElement.scrollWidth<=innerWidth+1',name+' RTL width '+route)
                priority.shot(browser,run,route.replace('/','-')+'-ar-'+name)
                browser.button('English','.language-switcher');browser.expect('document.documentElement.scrollWidth<=innerWidth+1',name+' LTR width '+route)
                priority.shot(browser,run,route.replace('/','-')+'-en-'+name);browser.button('العربية','.language-switcher')
            browser.js("document.querySelector('.mobile-menu').click()")
            browser.expect("document.querySelector('.sidebar').classList.contains('sidebar-open') && document.activeElement===document.querySelector('.mobile-close')",name+' mobile menu focus')
            browser.call('Input.dispatchKeyEvent',type='keyDown',key='Escape',code='Escape',windowsVirtualKeyCode=27)
            browser.call('Input.dispatchKeyEvent',type='keyUp',key='Escape',code='Escape',windowsVirtualKeyCode=27)
            browser.expect("!document.querySelector('.sidebar').classList.contains('sidebar-open') && document.activeElement===document.querySelector('.mobile-menu')",name+' menu closed and focus restored')
            checks.append(name+' bilingual responsive pages and keyboard menu')
        browser.call('Emulation.setDeviceMetricsOverride',width=1440,height=1000,deviceScaleFactor=1,mobile=False)
        browser.button('English','.language-switcher');browser.go('/operations-research?risk=stress');browser.button('Load synthetic reference','.ap-form');browser.button('Calculate risk assessment','.ap-form')
        browser.expect(browser.has('Worst modeled shortage','.risk-results'),'Risk result')
        browser.expect("Boolean(document.querySelector('.risk-shortage-bars progress')) && getComputedStyle(document.querySelector('.risk-shortage-bars progress')).accentColor==='rgb(161, 47, 53)'",'Shortage visual danger semantics')
        browser.js("document.querySelector('.risk-shortage-bars').scrollIntoView({block:'center'})");priority.shot(browser,run,'risk-shortage-en-desktop')
        checks.append('Actual forecast chart and risk shortage color')
    finally:
        (run/'presentation-checks.json').write_text(json.dumps(checks,indent=2),encoding='utf8')
        if browser:browser.socket.close()
        if chrome.poll() is None:chrome.terminate();chrome.wait(timeout=15)
    assert footprint.fingerprint(sql)==before
    print('PASS corporate presentation, keyboard, responsive chart/forms, financial reconciliation and unchanged ERP fingerprint',flush=True)

def smoke(run,env,sql,support,password,original):
    if RETAIN_FOUNDATION:
        retained=priority.ARTIFACTS/'corporate-v2-189960b3b1'
        assert len(json.loads((retained/'route-audit.json').read_text(encoding='utf8')))==45
        print('Retaining passed foundation acceptance from',retained.name,flush=True)
    else:foundation.smoke(run,env,sql,support,password,original)
    presentation_checks(run,env,sql,support,password)
    nested=run/'intelligence-regression';nested.mkdir()
    risk.smoke(nested,env,sql,support,password,original)

if __name__=='__main__':
    print(check_resources(),flush=True)
    assert '--fresh' in sys.argv
    if RETAIN_FOUNDATION:sys.argv.remove('--retain-foundation')
    priority.DB_PORT,priority.API_PORT,priority.UI_PORT,priority.CHROME_PORT=55504,18904,15904,19904
    priority.API,priority.UI='http://127.0.0.1:18904','http://127.0.0.1:15904'
    with socket.socket() as listener:listener.bind(('127.0.0.1',18104))
    try:priority.main(sys.modules[__name__])
    except KeyboardInterrupt:pass
