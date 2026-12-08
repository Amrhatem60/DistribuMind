import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { randomBytes, randomUUID } from 'node:crypto'
import { readFileSync } from 'node:fs'
import { createServer } from 'node:http'
import { setTimeout as delay } from 'node:timers/promises'

const ui = 'http://localhost:15895'
const api = 'http://127.0.0.1:18894'
const provider = 'http://127.0.0.1:18893'
const fixtureContainer = 'distribumind-phase21-verification'
const fixtureId = n => '21000000-0000-0000-0000-' + String(n).padStart(12,'0')
const period = 'from=2026-01-01&to=2026-01-31'
const payloadPeriod = '2026-01-01/2026-01-31'
const roles = ['ADMIN','MANAGER','PURCHASING','WAREHOUSE','SALES_REP','FINANCE','DELIVERY','DELIVERY_COORDINATOR','PEER']
const accounts = Object.fromEntries(roles.map(role => [role, {
  email: `phase21-${role.toLowerCase()}@example.test`, password: randomBytes(24).toString('hex'),
}]))
const tokens = {}
const sessions = {}

async function call(method, path, { role, body, status = 200, headers = {} } = {}) {
  const url = path.startsWith('/auth/') ? api+path : api+'/api/v1'+path
  const response = await fetch(url, { method, headers: {
    ...(role ? { Authorization: 'Bearer '+tokens[role] } : {}),
    ...(body !== undefined ? { 'Content-Type':'application/json' } : {}), ...headers,
  }, body:body === undefined ? undefined : JSON.stringify(body), signal:AbortSignal.timeout(45000) })
  assert.equal(response.status,status,`${role ?? 'public'} ${method} ${path}`)
  return response.status === 204 ? null : response.json()
}

function disposableSql(sql) {
  const [container] = JSON.parse(execFileSync('docker',['inspect',fixtureContainer],{encoding:'utf8'}))
  assert.equal(container.Name,'/'+fixtureContainer)
  assert.equal(container.Config.Labels['distribumind.disposable'],'phase21')
  assert.ok(container.HostConfig.AutoRemove)
  assert.deepEqual(container.NetworkSettings.Ports['5432/tcp'],[{HostIp:'127.0.0.1',HostPort:'55439'}])
  execFileSync('docker',['exec','-i',fixtureContainer,'psql','-q','-v','ON_ERROR_STOP=1','-U','postgres','-d','distribumind_verify'],{
    input:sql, stdio:['pipe','pipe','inherit'],
  })
}

async function createFixtures() {
  const probeId=randomUUID(), probePassword=randomBytes(24).toString('hex')
  disposableSql(`CREATE EXTENSION IF NOT EXISTS pgcrypto;
    INSERT INTO users(id,full_name,email,password_hash)
    VALUES ('${probeId}','Disposable connection guard','phase21-connection-guard@example.test',crypt('${probePassword}',gen_salt('bf',10)));`)
  const guard=await call('POST','/auth/login',{body:{email:'phase21-connection-guard@example.test',password:probePassword}})
  assert.equal(guard.user.id,probeId,'Spring must be connected to the disposable test database')
  for (const account of Object.values(accounts)) {
    const result = await call('POST','/auth/register',{body:{
      ...account, fullName:'ERP verification account', confirmPassword:account.password,
    }})
    assert.deepEqual(result.user.roles,['SALES_REP'])
  }
  disposableSql(readFileSync(new URL('./fixtures.sql',import.meta.url)))
  for (const role of roles) {
    const session=await call('POST','/auth/login',{body:accounts[role]})
    assert.deepEqual(session.user.roles,[role==='PEER'?'DELIVERY':role])
    sessions[role]=session
    tokens[role]=session.accessToken
  }
}

async function verifyRoleScope() {
  for (const role of ['ADMIN','PURCHASING','SALES_REP']) {
    await call('GET','/delivery-plans',{role,status:403})
  }
  for (const role of ['MANAGER','DELIVERY_COORDINATOR','WAREHOUSE','FINANCE']) {
    assert.equal((await call('GET','/delivery-plans',{role})).length,2)
  }
  for (const [role,own,other] of [['DELIVERY',12,13],['PEER',13,12]]) {
    assert.deepEqual((await call('GET','/delivery-plans',{role})).map(plan=>plan.id),[fixtureId(own)])
    await call('GET','/delivery-plans/'+fixtureId(other),{role,status:404})
    await call('GET','/vehicles',{role,status:403})
    await call('POST','/delivery-plans/'+fixtureId(own)+'/complete',{role,status:403})
  }
  await call('PATCH',`/delivery-plans/${fixtureId(12)}/stops/${fixtureId(14)}`,{role:'PEER',status:404,body:{result:'FAILED'}})
  await call('GET','/customers/'+fixtureId(6),{role:'SALES_REP'})
  await call('GET','/customers/'+fixtureId(7),{role:'SALES_REP',status:404})
  await call('GET','/assistant/conversations',{role:'SALES_REP',status:403})
  await call('GET','/users',{role:'MANAGER',status:403})
  await call('GET','/users',{role:'ADMIN'})
  await call('GET','/roles',{role:'ADMIN'})
  console.log('Authorization: nine separate accounts, assigned plans, cross-owner denial and vertical permissions passed.')
}

async function verifyIdentityLifecycle() {
  const role='PEER'
  const previous=sessions[role]
  const refreshed=await call('POST','/auth/refresh',{body:{refreshToken:previous.refreshToken}})
  tokens[role]=refreshed.accessToken
  await call('POST','/auth/refresh',{status:409,body:{refreshToken:previous.refreshToken}})
  await call('PATCH',`/users/${previous.user.id}/status`,{role:'ADMIN',body:{active:false}})
  await call('GET','/auth/me',{role,status:401})
  await call('POST','/auth/refresh',{status:409,body:{refreshToken:refreshed.refreshToken}})
  await call('PATCH',`/users/${previous.user.id}/status`,{role:'ADMIN',body:{active:true}})
  await call('POST','/auth/login',{body:accounts[role]})
  console.log('Identity: refresh rotation, replay denial, deactivation, refresh revocation and reactivation passed.')
}

async function verifyOperations() {
  const roles = {buyer:'PURCHASING',boss:'MANAGER',stock:'WAREHOUSE'}
  const order = {supplierId:fixtureId(3),orderDate:'2026-01-02',items:[{productId:fixtureId(4),quantity:10,unitCost:15}]}
  const draft = await call('POST','/purchase-orders',{role:roles.buyer,body:order,status:201})
  await call('POST',`/purchase-orders/${draft.id}/approve`,{role:roles.buyer,status:403})
  await call('POST',`/purchase-orders/${draft.id}/submit`,{role:roles.buyer})
  const approved = await call('POST',`/purchase-orders/${draft.id}/approve`,{role:roles.boss})
  assert.equal(approved.status,'APPROVED')
  const receipt = await call('POST','/goods-receipts',{role:roles.stock,status:201,body:{
    purchaseOrderId:approved.id,receivedDate:'2026-01-03',warehouseId:fixtureId(5),
    items:[{purchaseOrderItemId:approved.items[0].id,receivedQuantity:4,acceptedQuantity:3}],
  }})
  await call('POST',`/goods-receipts/${receipt.id}/post`,{role:roles.stock})
  await call('POST',`/goods-receipts/${receipt.id}/post`,{role:roles.stock,status:409})
  const shortClosed = await call('POST',`/purchase-orders/${draft.id}/cancel`,{role:roles.boss})
  assert.equal(shortClosed.status,'CLOSED')
  const balance = await call('GET','/inventory/balances?productId='+fixtureId(4),{role:roles.stock})
  assert.equal(Number(balance[0].quantity),3)
  const cancelDraft = await call('POST','/purchase-orders',{role:roles.buyer,body:order,status:201})
  assert.equal((await call('POST',`/purchase-orders/${cancelDraft.id}/cancel`,{role:roles.buyer})).status,'CANCELLED')

  const otherWarehouse=await call('POST','/warehouses',{role:'ADMIN',status:201,body:{
    code:'P21-W2',name:'Verification receiving warehouse',address:'Verification receiving address',
  }})
  const change=await call('POST','/inventory/transfers',{role:roles.stock,status:201,body:{
    sourceWarehouseId:fixtureId(5),destinationWarehouseId:otherWarehouse.id,items:[{productId:fixtureId(4),quantity:1}],
  }})
  await call('POST',`/inventory/transfers/${change.id}/receive`,{role:roles.stock,status:409})
  assert.equal((await call('POST',`/inventory/transfers/${change.id}/dispatch`,{role:roles.stock})).status,'IN_TRANSIT')
  assert.equal((await call('POST',`/inventory/transfers/${change.id}/receive`,{role:roles.stock})).status,'POSTED')
  assert.equal((await call('GET','/inventory/balances?productId='+fixtureId(4),{role:roles.stock})).reduce((sum,row)=>sum+Number(row.quantity),0),3)

  const report=await call('GET','/analytics/workspace?'+period,{role:roles.boss})
  assert.equal(report.detailed.customers.length,2)
  assert.equal(report.detailed.receiptValue[0].value,45)
  await call('GET','/analytics/profitability?'+period,{role:'FINANCE'})
  const paymentKey=randomUUID()
  const paymentBody={customerId:fixtureId(6),paymentDate:'2026-01-08',amount:100,method:'CASH',
    allocations:[{invoiceId:fixtureId(9),amount:100}]}
  const payment=await call('POST','/payments',{role:'FINANCE',headers:{'Idempotency-Key':paymentKey},body:paymentBody,status:201})
  assert.equal((await call('POST','/payments',{role:'FINANCE',headers:{'Idempotency-Key':paymentKey},body:paymentBody,status:201})).id,payment.id)
  const history=await call('GET','/invoices/'+fixtureId(9),{role:'FINANCE'})
  assert.equal(history.invoice.outstanding,2350)
  assert.deepEqual(history.paymentHistory.map(entry=>entry.allocatedAmount),[100])
  assert.deepEqual((await call('GET','/invoices/'+fixtureId(9),{role:'SALES_REP'})).paymentHistory,[])

  const failedStop=await call('PATCH',`/delivery-plans/${fixtureId(12)}/stops/${fixtureId(14)}`,{
    role:'DELIVERY',body:{result:'FAILED',proofReference:'Verification recipient unavailable'},
  })
  assert.equal(failedStop.stops[0].status,'FAILED')
  const complete=await call('POST',`/delivery-plans/${fixtureId(12)}/complete`,{role:'DELIVERY_COORDINATOR',body:{}})
  assert.equal(complete.status,'COMPLETED')
  const events=await call('GET','/audit-events?size=100',{role:roles.boss})
  for (const required of ['GOODS_RECEIPT_POSTED','STOCK_TRANSFER_DISPATCHED','STOCK_TRANSFER_RECEIVED','DELIVERY_STOP_FAILED','DELIVERY_COMPLETED']) {
    assert.ok(events.content.some(event=>event.action===required),required)
  }

  const models={
    NEW_WAREHOUSE:{setupCost:100,monthlyRent:20,months:3},
    PRICE_CHANGE:{productId:fixtureId(4),newUnitPrice:250,volumeChangePercent:0},
    LARGER_PURCHASE:{productId:fixtureId(4),warehouseId:fixtureId(5),baselineQty:3,baselineUnitCost:15,newQty:8,newUnitCost:12},
    ADD_VEHICLES:{vehicleCount:1,vehicleCapacityKg:500,monthlyCostPerVehicle:300},
    INCREASE_CREDIT:{customerId:fixtureId(6),newCreditLimit:8000,additionalCreditSales:300},
    CHANGE_SUPPLIER:{supplierId:fixtureId(3),productId:fixtureId(4),comparisonQty:5,newUnitCost:10,newLeadDays:2},
  }
  let savedScenario
  for (const [scenarioType,inputs] of Object.entries(models)) {
    const scenario=await call('POST','/scenarios',{role:roles.boss,body:{
      name:`Verify ${scenarioType}`,scenarioType,baselinePeriod:payloadPeriod,inputs,
    },status:201})
    const result=await call('POST',`/scenarios/${scenario.id}/run`,{role:roles.boss})
    assert.ok(result.metrics.length>0,scenarioType)
    savedScenario=scenario.id
  }
  console.log('Workflow APIs: procurement, stock quantity, partial payment, delivery failure/completion, audit and six scenario runs passed.')
  return savedScenario
}

let available=true
const gate=createServer(async (request,response)=>{
  if(!available){response.writeHead(503).end();return}
  try{
    const body=[]
    for await(const chunk of request) body.push(chunk)
    const upstream=await fetch(provider+request.url,{
      method:request.method, headers:{authorization:request.headers.authorization??'',
        'content-type':request.headers['content-type']??'application/json'},
      body:request.method==='GET'?undefined:Buffer.concat(body),signal:AbortSignal.timeout(20000),
    })
    response.writeHead(upstream.status,{'content-type':upstream.headers.get('content-type')??'application/json'})
      .end(Buffer.from(await upstream.arrayBuffer()))
  }catch{response.writeHead(502).end()}
})

async function verifyStandaloneAi(scenarioId) {
  const role='MANAGER'
  const paths=[['GET','/analytics/dashboard/summary?'+period],['GET','/inventory/demand-plan/insights?'+period+'&coverageDays=30'],
    ['POST',`/scenarios/${scenarioId}/explain`]]
  await call('GET',paths[0][1],{role:'FINANCE',status:403})
  await call('GET',paths[1][1],{role:'FINANCE',status:403})
  await call('POST',paths[2][1],{role:'WAREHOUSE',status:403})
  const empty=await call('GET','/inventory/demand-plan/insights?from=2025-01-01&to=2025-01-31&coverageDays=30',{role})
  assert.equal(empty.source,'local')
  available=false
  for (const [method,path] of paths) await call(method,path,{role,status:503})
  available=true
  for (const [method,path] of paths) {
    const explanation=await call(method,path,{role})
    assert.equal(explanation.source??explanation.aiSummarySource,'simulated')
  }
  console.log('Standalone AI: three permission denials, empty demand, outage and real FastAPI mock recovery passed.')
}

async function verifyOrderToCashAndReturns() {
  const day=new Intl.DateTimeFormat('en-CA',{timeZone:'Africa/Cairo'}).format(new Date())
  const productId=fixtureId(4), customerId=fixtureId(6), warehouseId=fixtureId(5)
  const manager='MANAGER', sales='SALES_REP', warehouse='WAREHOUSE', finance='FINANCE'
  const tiers=[
    {productId,minQty:0,unitPrice:30},
    {productId,minQty:2,unitPrice:25},
  ]
  await call('POST','/price-lists',{role:manager,status:201,
    body:{name:'P21 general prices',active:true,items:[{productId,minQty:0,unitPrice:35}]}})
  await call('POST','/price-lists',{role:manager,status:201,
    body:{name:'P21 customer prices',active:true,customerId,items:tiers}})
  await call('POST','/price-lists',{role:manager,status:409,
    body:{name:'P21 overlapping customer prices',active:true,customerId,items:tiers}})
  const quote=await call('GET',`/pricing/quote?customerId=${customerId}&productId=${productId}&quantity=2&date=${day}`,{role:sales})
  assert.equal(quote.unitPrice,25)
  assert.equal(quote.customerSpecific,true)

  const draft=await call('POST','/sales-orders',{role:sales,status:201,body:{
    customerId,warehouseId,orderDate:day,paymentType:'CREDIT',items:[{productId,quantity:2,discount:0}],
  }})
  const order=`/sales-orders/${draft.order.id}`
  assert.equal((await call('POST',order+'/confirm',{role:sales,body:{}})).order.status,'CONFIRMED')
  const issueBody={items:[{orderItemId:draft.items[0].id,quantity:1}]}
  const issueKey=randomUUID()
  await call('POST',order+'/fulfil',{role:sales,body:issueBody,status:403,headers:{'Idempotency-Key':issueKey}})
  const issue=async key=>call('POST',order+'/fulfil',{role:warehouse,body:issueBody,status:201,headers:{'Idempotency-Key':key}})
  const first=await issue(issueKey)
  assert.equal((await issue(issueKey)).id,first.id)
  assert.equal((await call('GET',order,{role:sales})).order.status,'PARTIALLY_FULFILLED')
  await issue(randomUUID())
  assert.equal((await call('GET',order,{role:sales})).order.status,'FULFILLED')
  const invoice=await call('POST','/invoices',{role:finance,status:201,
    body:{salesOrderId:draft.order.id,fulfilmentIds:[first.id]}})
  const invoiceId=invoice.invoice.id
  await call('POST',`/invoices/${invoiceId}/issue`,{role:sales,status:403})
  const posted=await call('POST',`/invoices/${invoiceId}/issue`,{role:finance})
  assert.equal(posted.invoice.total,25)

  const requested=await call('POST','/returns',{role:warehouse,status:201,body:{
    invoiceId,reason:'Verification item returned',items:[{fulfilmentItemId:first.items[0].id,quantity:1}],
  }})
  await call('POST',`/returns/${requested.id}/inspect`,{role:warehouse,body:{
    items:[{returnItemId:requested.items[0].id,disposition:'RESTOCKABLE',warehouseId}],
  }})
  await call('POST',`/returns/${requested.id}/approve`,{role:warehouse,status:403})
  await call('POST',`/returns/${requested.id}/approve`,{role:finance})
  assert.equal((await call('POST',`/returns/${requested.id}/receive`,{role:warehouse})).status,'RECEIVED')
  await call('POST',`/returns/${requested.id}/receive`,{role:warehouse,status:409})
  const credited=await call('GET',`/invoices/${invoiceId}`,{role:finance})
  assert.equal(credited.invoice.approvedCredits,25)
  assert.equal(credited.invoice.outstanding,0)
  const balance=await call('GET',`/inventory/balances?productId=${productId}&warehouseId=${warehouseId}`,{role:warehouse})
  assert.equal(balance[0].quantity,1)
  console.log('Order and returns: price precedence, overlap denial, confirmation, partial/replayed issue, invoice, credit and one-time restock passed.')
}

async function connectBrowser() {
  const tabs=await fetch('http://127.0.0.1:19892/json/list').then(response=>response.json())
  const socket=new WebSocket(tabs.find(tab=>tab.type==='page').webSocketDebuggerUrl)
  await new Promise((resolve,reject)=>{
    socket.addEventListener('open',resolve,{once:true})
    socket.addEventListener('error',reject,{once:true})
  })
  let next=0
  const pending=new Map(), uncaught=[]
  socket.onmessage=event=>{
    const message=JSON.parse(event.data)
    if(message.method==='Runtime.exceptionThrown') uncaught.push(message.params.exceptionDetails.text)
    const operation=pending.get(message.id)
    if(operation){
      pending.delete(message.id)
      if(message.error) operation.reject(new Error(message.error.message))
      else operation.resolve(message.result)
    }
  }
  const cdp=(method,params={})=>new Promise((resolve,reject)=>{
    const id=++next
    pending.set(id,{resolve,reject})
    socket.send(JSON.stringify({id,method,params}))
  })
  async function js(expression) {
    const reply=await cdp('Runtime.evaluate',{expression,returnByValue:true,awaitPromise:true})
    if(reply.exceptionDetails) throw new Error(reply.exceptionDetails.text)
    return reply.result.value
  }
  async function expect(expression,label) {
    for(let attempt=0;attempt<100;attempt++){
      if(await js(expression).catch(()=>false)) return
      await delay(180)
    }
    throw new Error(label+'\n'+(await js('document.body.innerText')).slice(0,1200))
  }
  const has=text=>`document.body.innerText.includes(${JSON.stringify(text)})`
  const click=async selector=>{
    await expect(`Boolean(document.querySelector(${JSON.stringify(selector)}))`,selector)
    await js(`document.querySelector(${JSON.stringify(selector)}).click()`)
  }
  const button=async label=>{
    const match=`[...document.querySelectorAll('button')].find(b=>!b.disabled&&b.textContent.trim()===${JSON.stringify(label)})`
    await expect(`Boolean(${match})`,label)
    await js(`${match}.click()`)
  }
  async function fill(selector,value) {
    await js(`(()=>{const el=document.querySelector(${JSON.stringify(selector)});el.focus();el.select()})()`)
    await cdp('Input.insertText',{text:value})
  }
  const width=(w,h)=>cdp('Emulation.setDeviceMetricsOverride',{width:w,height:h,deviceScaleFactor:1,mobile:w<700})
  await cdp('Page.enable')
  await cdp('Runtime.enable')
  async function go(path) {
    const old=await js('performance.timeOrigin')
    await cdp('Page.navigate',{url:ui+path})
    await expect(`performance.timeOrigin!==${old}&&document.readyState!=='loading'`,path)
  }
  return {js,expect,has,click,button,fill,go,width,uncaught,close:()=>socket.close()}
}

async function verifyBrowser() {
  const b=await connectBrowser()
  try {
    await b.width(1440,900)
    await b.go('/welcome')
    await b.js('sessionStorage.removeItem("distribumind_session")')
    await b.go('/')
    await b.expect(b.has('Intelligent distribution.'),'welcome')
    await b.go('/login')
    await b.expect(b.has('Welcome back'),'login')
    await b.fill('input[name=email]',accounts.MANAGER.email)
    await b.fill('#account-password',accounts.MANAGER.password)
    await b.button('Sign in')
    await b.expect(b.has('Business dashboard'),'dashboard')
    async function changeDate(index,value){
      await b.js(`(()=>{
        const field=document.querySelectorAll('.dashboard-period input')[${index}];
        Object.getOwnPropertyDescriptor(HTMLInputElement.prototype,'value').set.call(field,${JSON.stringify(value)});
        field.dispatchEvent(new Event('input',{bubbles:true}));field.dispatchEvent(new Event('change',{bubbles:true}));
      })()`)
    }
    await changeDate(0,'2026-01-01')
    await changeDate(1,'2026-01-31')
    await b.expect(`Boolean(document.querySelector('.chart-card[aria-label="Invoiced revenue"] svg.recharts-surface'))`,'populated chart')
    await b.button('Explain operational KPIs')
    await b.expect(b.has('Simulated AI'),'summary')
    await b.js(`(()=>{
      const normal=window.fetch;
      window.fetch=(url,options)=>{
        if(String(url).includes('/analytics/')&&String(url).includes('to=2026-02-01'))
          return new Promise(resolve=>setTimeout(()=>resolve(new Response('{"message":"Delayed fixture failure"}',{status:503,headers:{'Content-Type':'application/json'}})),700));
        if(String(url).includes('/analytics/')&&String(url).includes('to=2026-02-03'))
          return Promise.resolve(new Response('{"message":"Current fixture failure"}',{status:503,headers:{'Content-Type':'application/json'}}));
        return normal(url,options);
      };
    })()`)
    await changeDate(1,'2026-02-01')
    await changeDate(1,'2026-02-03')
    await b.expect(b.has('Current fixture failure'),'current failed report')
    assert.equal(await b.js(b.has('2,450')),false,'stale KPI was cleared')
    assert.equal(await b.js(b.has('Simulated AI')),false,'stale summary was cleared')
    await changeDate(1,'2026-01-31')
    await delay(850)
    await b.expect(`!document.body.innerText.includes('fixture failure')&&Boolean(document.querySelector('.recharts-surface'))`,'current report recovered despite older request')
    await changeDate(1,'2026-01-01')
    await b.expect(b.has('No activity to display'),'empty selection')
    for(const [width,height] of [[820,1000],[390,844]]){
      await b.width(width,height)
      await b.expect('document.documentElement.scrollWidth<=innerWidth','viewport '+width)
    }
    await b.width(1440,900)
    await b.click('nav a[href="/assistant"]')
    available=false
    await b.button('Summarize this month’s invoiced sales.')
    await b.expect(b.has('Response unavailable'),'failed saved message')
    await b.go('/assistant')
    await b.button('Summarize this month’s invoiced sales.')
    await b.expect(b.has('Response unavailable'),'failure persisted on reload')
    available=true
    await b.button('Retry message')
    await b.expect(b.has('Simulated AI'),'successful retry after FastAPI recovery')
    assert.equal(await b.js('document.querySelectorAll(".chat-user").length'),1)
    assert.equal(await b.js('document.querySelectorAll(".chat-assistant").length'),1)
    await b.click('nav a[href="/deliveries"]')
    await b.expect(b.has('P21-D1'),'delivery fixture')
    const row='[...document.querySelectorAll("tr")].find(r=>r.textContent.includes("P21-D1"))'
    await b.js(`${row}.querySelector("button").click()`)
    await b.expect(b.has('Schematic route'),'delivery schematic')
    await b.expect(b.has('Verification stop address'),'persisted route data')
    assert.deepEqual(b.uncaught,[])
    console.log('Chrome: login, populated/empty/out-of-order/failed dashboard, tablet/mobile layout, persisted chat retry and schematic passed.')
  } finally { b.close() }
}

await new Promise((resolve,reject)=>gate.once('error',reject).listen(18896,'127.0.0.1',resolve))
try{
  const mock=await fetch(provider+'/ready').then(response=>response.json())
  assert.equal(mock.mode,'mock','Run verification with AI_MOCK_MODE=true')
  await createFixtures()
  await verifyRoleScope()
  await verifyIdentityLifecycle()
  const scenarioId=await verifyOperations()
  await verifyStandaloneAi(scenarioId)
  await verifyOrderToCashAndReturns()
  await verifyBrowser()
} finally { gate.close() }
