export const riskModes={stress:'Stress-test a plan',simulate:'Estimate conditional exposure',robust:'Conservative purchase plan',stochastic:'Expected-cost purchase plan'}
export const scenarioTemplate=()=>({name:'',probability:null,demand:null,budget:null,storage:null,horizonDays:30,terms:{},recourseCapacity:null,recoursePrice:null,shortagePenalty:null,maximumUnmet:null,contributionPerServedUnit:null})
export const supplierTemplate=()=>({name:'',eligible:false,minimum:null,multiple:null,fixedCost:null})
export const termsTemplate=()=>({price:null,transportPerUnit:null,capacity:null,leadDays:null})
export const blankRisk=()=>({unit:'',integer:true,openingAvailable:null,suppliers:[],scenarios:[scenarioTemplate()],fixedOrders:{}})
export function riskReference(mode){
  const buying=['robust','stochastic'].includes(mode)
  const rows=[['Base',.5,100],['Favorable',.2,80],['Adverse',.3,140]]
  return {unit:'EA',integer:true,openingAvailable:buying?0:100,suppliers:buying?[{name:'Supplier A',eligible:true,minimum:0,multiple:1,fixedCost:0}]:[],scenarios:rows.map(([name,probability,demand])=>({name,probability,demand,budget:1000,storage:500,horizonDays:30,terms:buying?{'Supplier A':{price:1,transportPerUnit:0,capacity:500,leadDays:5}}:{},recourseCapacity:100,recoursePrice:3,shortagePenalty:10,maximumUnmet:0,contributionPerServedUnit:5})),fixedOrders:buying?null:{}}
}
export function renameSupplier(plan,index,name){
  const old=plan.suppliers[index].name
  if(plan.suppliers.some((row,i)=>i!==index&&row.name===name))throw new Error('Supplier labels must be unique.')
  const rename=map=>Object.fromEntries(Object.entries(map??{}).map(([key,value])=>[key===old?name:key,value]))
  return {...plan,suppliers:plan.suppliers.map((row,i)=>i===index?{...row,name}:row),scenarios:plan.scenarios.map(row=>({...row,terms:rename(row.terms)})),fixedOrders:plan.fixedOrders==null?null:rename(plan.fixedOrders)}
}
export function addSupplier(plan){
  let index=plan.suppliers.length+1;while(plan.suppliers.some(row=>row.name===`Supplier ${index}`))index++
  const name=`Supplier ${index}`
  return {...plan,suppliers:[...plan.suppliers,{...supplierTemplate(),name}],scenarios:plan.scenarios.map(row=>({...row,terms:{...row.terms,[name]:termsTemplate()}})),fixedOrders:plan.fixedOrders==null?null:{...plan.fixedOrders,[name]:null}}
}
export function removeSupplier(plan,index){
  const name=plan.suppliers[index].name
  const remove=map=>Object.fromEntries(Object.entries(map??{}).filter(([key])=>key!==name))
  return {...plan,suppliers:plan.suppliers.filter((_,i)=>i!==index),scenarios:plan.scenarios.map(row=>({...row,terms:remove(row.terms)})),fixedOrders:plan.fixedOrders==null?null:remove(plan.fixedOrders)}
}
const rounded=value=>Math.round(value*1e6)/1e6
export function stressVariant(plan,type){
  if(plan.scenarios.length>=8)throw new Error('Use at most eight scenarios.')
  const base=plan.scenarios[0]
  const required=[base.demand,base.storage,...Object.values(base.terms).flatMap(row=>[row.price,row.transportPerUnit,row.leadDays,row.capacity])]
  if(required.some(value=>value==null||!Number.isFinite(value)))throw new Error('Complete the base demand, storage and supplier terms first.')
  const names={demand:'Demand +20%',price:'Supplier price +15%',lead:'Lead time +7 days',transport:'Transport cost +25%',capacity:'Capacity -20%',combined:'Combined adverse assumptions'}
  const change=key=>type===key||type==='combined'
  let name=names[type],suffix=2;while(plan.scenarios.some(row=>row.name===name))name=names[type]+' ('+suffix+++')'
  const variant={...base,name,probability:null,demand:change('demand')?rounded(base.demand*1.2):base.demand,storage:change('capacity')?rounded(base.storage*.8):base.storage,terms:Object.fromEntries(Object.entries(base.terms).map(([name,t])=>[name,{...t,price:change('price')?rounded(t.price*1.15):t.price,transportPerUnit:change('transport')?rounded(t.transportPerUnit*1.25):t.transportPerUnit,leadDays:change('lead')?t.leadDays+7:t.leadDays,capacity:change('capacity')?(plan.integer?Math.floor(t.capacity*.8):rounded(t.capacity*.8)):t.capacity}]))}
  return {...plan,scenarios:[...plan.scenarios.map(row=>({...row,probability:null})),variant]}
}

export function riskFromPurchase(form,orders){
  const product=form.products[0]
  const suppliers=form.offers.map(row=>({name:row.supplier,eligible:row.eligible,minimum:row.minimum,multiple:row.multiple,fixedCost:row.fixedOrderCost}))
  const terms=Object.fromEntries(form.offers.map(row=>[row.supplier,{price:row.unitCost,transportPerUnit:row.transportPerUnit,capacity:row.capacity,leadDays:row.leadDays}]))
  const fixedOrders=Object.fromEntries(suppliers.map(s=>[s.name,orders.find(row=>row.supplier===s.name)?.quantity??0]))
  const storage=form.storageCapacity!=null&&product.storagePerUnit>0?Math.floor(form.storageCapacity/product.storagePerUnit*1e6)/1e6:null
  return {unit:product.unit,integer:suppliers.every(s=>Number.isInteger(s.multiple))&&Number.isInteger(product.available),openingAvailable:product.available,suppliers,fixedOrders,scenarios:[{...scenarioTemplate(),name:'Carried base purchase plan',demand:product.demand,budget:form.budget,storage,horizonDays:form.deadlineDays,terms}]}
}

export function riskFromWhatIf(result){
  const first=result.alternatives[0]
  const stock=first.metrics.find(row=>row.name==='Available stock')?.baselineValue??null
  const baseline=first.metrics.find(row=>row.name==='Demand quantity')?.baselineValue??null
  const scenario=(name,demand)=>({...scenarioTemplate(),name,demand,budget:0,storage:0,horizonDays:null,contributionPerServedUnit:0})
  return {...blankRisk(),unit:result.unit,integer:Number.isInteger(stock),openingAvailable:stock,scenarios:[scenario('What-If baseline',baseline),...result.alternatives.slice(0,7).map((row,index)=>scenario(`${index+1}. ${row.name}`,row.metrics.find(m=>m.name==='Demand quantity')?.proposedValue??null))]}
}
