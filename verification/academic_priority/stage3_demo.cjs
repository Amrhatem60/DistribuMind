process.env.PLAYWRIGHT_BROWSERS_PATH = require("node:path").join(process.env.LOCALAPPDATA,"ms-playwright"); // Reuse the existing recording binary; new outputs use D:.
const { chromium } = require('../../../DistribuMind-Priority/artifacts/academic-demo/video/node_modules/playwright');
const path = require('node:path');
const fs = require('node:fs');
const assert = require('node:assert/strict');
const run = process.argv[2];
const media = 'D:/Dev/DistribuMind-Workspace/media';
const out = path.join(media, 'recordings', path.basename(run));
const shots = path.join(media, 'screenshots', path.basename(run));
fs.mkdirSync(out, { recursive: true }); fs.mkdirSync(shots, { recursive: true });
const base = 'http://127.0.0.1:15906';
const checks=[];
async function login(browser,email){
  const context=await browser.newContext({viewport:{width:1440,height:900}});
  const page=await context.newPage();
  await page.goto(base+'/login');
  await page.locator('input[name="identifier"]').fill(email);
  await page.getByRole('button',{name:'Get sign-in code'}).click();
  const code=await page.locator('.phase-e-mock-code strong').textContent({timeout:15000});
  await page.locator('input[name="code"]').fill(code.trim());
  await page.getByRole('button',{name:'Verify code'}).click();
  await page.waitForURL(url=>!url.pathname.includes('login'));
  return {context,page};
}
async function shot(page,name){await page.screenshot({path:path.join(shots,name+'.png')}); checks.push(name);}
async function pause(page){await page.waitForTimeout(1600);}
async function goto(page,route){await page.goto(base+route);await page.locator('h1').first().waitFor();await pause(page);}
(async()=>{
  const browser=await chromium.launch({executablePath:'C:/Program Files/Google/Chrome/Application/chrome.exe',headless:true,args:['--disable-gpu','--disable-background-networking','--renderer-process-limit=2']});
  try {
    const auth=await login(browser,'stage1-browser@example.test');
    const session=await auth.page.evaluate(()=>sessionStorage.getItem('distribumind_session'));
    assert(session); await auth.context.close();
    const ctx=await browser.newContext({viewport:{width:1440,height:900},recordVideo:{dir:out,size:{width:1440,height:900}}});
    await ctx.addInitScript(value=>sessionStorage.setItem('distribumind_session',value),session);
    const page=await ctx.newPage();
    await goto(page,'/dashboard');await shot(page,'01-dashboard');
    await goto(page,'/decision-center');assert.equal(await page.getByRole('heading',{name:'Decision & Optimization Center'}).count(),1);await shot(page,'02-decision-center');
    await page.getByRole('link',{name:'Compare distribution costs'}).click();
    await page.getByRole('button',{name:/Load demonstration/}).click();await pause(page);
    await page.getByRole('button',{name:'Solve scenario'}).click();
    await page.getByText('Recommended decision',{exact:true}).waitFor();
    assert((await page.locator('.or-output .stat-strip').innerText()).includes('3,100'));
    await shot(page,'03-transport-solved');await page.locator('.or-recommendation').scrollIntoViewIfNeeded();await pause(page);await shot(page,'04-recommendation');
    await goto(page,'/decision-center');await page.getByRole('link',{name:'Review purchasing needs'}).click();await page.locator('.forecast-config').waitFor();await shot(page,'05-forecast');
    await goto(page,'/inventory');await shot(page,'06-inventory');
    await goto(page,'/purchase-orders');await shot(page,'07-purchasing');
    await goto(page,'/sales-orders');await shot(page,'08-sales');
    await goto(page,'/invoices');await shot(page,'09-invoices');
    await goto(page,'/assistant');await shot(page,'10-assistant');
    await page.getByRole('button',{name:'العربية',exact:true}).click();await goto(page,'/decision-center');assert.equal(await page.locator('html').getAttribute('dir'),'rtl');await shot(page,'11-center-ar');
    const recording=page.video();await ctx.close();assert(recording);const file=await recording.path();
    fs.writeFileSync(path.join(run,'demo-recording.json'),JSON.stringify({file,shots,checks},null,2));
    const warehouse=await login(browser,'or-warehouse@example.test');await goto(warehouse.page,'/decision-center');
    assert.equal(await warehouse.page.getByRole('link',{name:'Advanced Optimization'}).count(),0);
    assert.equal(await warehouse.page.getByRole('link',{name:'Review inventory'}).count(),1);
    assert.equal(await warehouse.page.getByRole('link',{name:'Compare distribution costs'}).count(),0);
    await warehouse.page.setViewportSize({width:390,height:844});await pause(warehouse.page);assert(await warehouse.page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));await shot(warehouse.page,'12-warehouse-mobile');await warehouse.context.close();
    const sales=await login(browser,'stage1-sales@example.test');await sales.page.goto(base+'/decision-center');await sales.page.getByRole('alert').waitFor();assert((await sales.page.getByRole('alert').innerText()).includes('do not grant access'));await sales.context.close();
    fs.writeFileSync(path.join(run,'stage3-browser.json'),JSON.stringify({status:'PASS',checks,recording:file,authorization:'Warehouse scoped links; Sales Rep denied; Super Admin solution and navigation'},null,2));
  } finally {await browser.close();}
})().catch(error=>{console.error(error.message);process.exitCode=1;});
