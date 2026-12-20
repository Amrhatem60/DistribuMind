import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useSearchParams } from 'react-router-dom'
import { apiRequest } from '../../services/api'
import { previousDays } from '../modules/forecastPresentation'
import './advancedProcurement.css'

const modes={capacity:'Product mix and capacity',load:'Delivery load recommendation',assignment:'Resource assignment',transport:'Multi-product distribution',strategies:'Compare decision strategies'}
const activity=(name,cost,contribution)=>({name,unit:'EA',domain:'LOTS',eligible:true,minimum:0,maximum:5,multiple:1,cost,fixedCost:0,contribution,coverage:1,use:{Labor:1},exclusiveGroup:null})
const referenceCapacity=()=>({resources:[{name:'Labor',unit:'hours',capacity:5}],activities:[activity('Product A',2,3),activity('Product B',1,1)],objective:'CONTRIBUTION',budget:8,minimumCoverage:null,baseline:null})
function reference(mode){
  if(mode==='capacity-compare')return {capacityPlans:[referenceCapacity(),{...referenceCapacity(),budget:6}]}
  if(mode==='transport-compare'){const plan=reference('transport');return {transportPlans:[plan,{...plan,offers:plan.offers.map(row=>({...row,costPerUnit:row.costPerUnit+1}))}]} }
  if(mode==='capacity')return referenceCapacity()
  if(mode==='strategies')return {plan:referenceCapacity(),coverageThresholds:[2,4,5]}
  if(mode==='load')return {weightCapacity:10,volumeCapacity:10,items:[['A',6,3,30],['B',5,4,24],['C',5,4,25],['D',4,1,18]].map(([name,weight,volume,benefit])=>({name,unit:'order',indivisible:true,eligible:true,quantity:1,weight,volume,benefit}))}
  if(mode==='assignment')return {teams:['A','B','C'].map(name=>({name,capacity:1,maximumTasks:1})),tasks:['1','2','3'].map(name=>({name,workload:1,mandatory:true,priority:1})),matches:[[9,2,7],[6,4,3],[5,8,1]].flatMap((costs,i)=>costs.map((cost,j)=>({team:'ABC'[i],task:String(j+1),eligible:true,cost}))),balanceWorkload:false}
  return {products:[{name:'Water',unit:'EA',integer:true,weight:1,volume:1},{name:'Rice',unit:'KG',integer:true,weight:2,volume:1}],stocks:[{origin:'A',product:'Water',available:3},{origin:'A',product:'Rice',available:2},{origin:'B',product:'Water',available:3}],demands:[{destination:'C',product:'Water',quantity:4},{destination:'C',product:'Rice',quantity:2}],routes:[{name:'AC',origin:'A',destination:'C',weightCapacity:6,volumeCapacity:10,fixedCost:0},{name:'BC',origin:'B',destination:'C',weightCapacity:3,volumeCapacity:10,fixedCost:0}],offers:[{route:'AC',product:'Water',costPerUnit:1,eligible:true},{route:'AC',product:'Rice',costPerUnit:2,eligible:true},{route:'BC',product:'Water',costPerUnit:3,eligible:true}],baseline:null}
}
const choices={objective:['CONTRIBUTION','COST','COVERAGE'],domain:['CONTINUOUS','LOTS','INDIVISIBLE']}
const optional=new Set(['baseline','exclusiveGroup','minimumCoverage','budget'])
function blank(value){
  if(Array.isArray(value))return [blank(value[0])]
  if(value&&typeof value==='object')return Object.fromEntries(Object.entries(value).map(([key,item])=>[key,choices[key]?item:blank(item)]))
  if(typeof value==='boolean')return false
  return value===null?null:typeof value==='number'?null:''
}
function Editor({value,example,keyName,onChange,locked=false}){
  const {t:localizeUi,field:fieldLabel}=useI18n('biSuite')
  if(keyName==='baseline'||keyName==='productId')return null
  if(Array.isArray(example))return <section className="ap-block"><div className="ap-block-heading"><h3>{fieldLabel(keyName)}</h3><button type="button" className="secondary-button" onClick={()=>onChange([...value,blank(example[0])])}>{localizeUi("Add row")}</button></div>
    {value.map((row,i)=><div className="ap-row" key={i}><Editor value={row} example={example[0]} keyName={String(i+1)} onChange={next=>onChange(value.map((item,j)=>i===j?next:item))}/>{value.length>1&&<button type="button" className="secondary-button" onClick={()=>onChange(value.filter((_,j)=>j!==i))}>{localizeUi("Remove row")+" "}{i+1}</button>}</div>)}</section>
  if(example&&typeof example==='object')return <div className="ap-fields">{Object.entries(value).map(([key,item])=><div key={key} className={example[key]&&typeof example[key]==='object'?'rp-wide':''}><Editor keyName={key} value={item} example={example[key]??item} locked={!!value.productId&&['weight','volume','unit'].includes(key)} onChange={next=>onChange({...value,[key]:next})}/></div>)}</div>
  if(choices[keyName])return <label>{fieldLabel(keyName)}<select value={value} onChange={e=>onChange(e.target.value)}>{choices[keyName].map(item=><option key={item} value={item}>{fieldLabel(item)}</option>)}</select></label>
  if(typeof example==='boolean')return <label className="ap-check"><input type="checkbox" checked={value} onChange={e=>onChange(e.target.checked)}/>{fieldLabel(keyName)}</label>
  const numeric=typeof example==='number'||['budget','minimumCoverage'].includes(keyName)
  return <label>{fieldLabel(keyName)}<input disabled={locked} type={numeric?'number':'text'} step={numeric?'any':undefined} required={!optional.has(keyName)} value={value??''} onChange={e=>onChange(e.target.value===''?null:numeric?Number(e.target.value):e.target.value)}/></label>
}
const fmt=new Intl.NumberFormat('en-EG',{maximumFractionDigits:4})
const show=value=>value==null?'—':typeof value==='number'?fmt.format(value):value
function Table({title,rows}){
  const {t:bt,field:fieldLabel}=useI18n('biSuite')
  if(!rows?.length)return null
  const cols=Object.keys(rows[0]);return <section className="ap-block"><h3>{bt(title)}</h3><div className="table-scroll" role="region" aria-label={bt(title)} tabIndex={0}><table className="data-table"><thead><tr>{cols.map(key=><th key={key}>{fieldLabel(key)}</th>)}</tr></thead><tbody>{rows.map((row,i)=><tr key={i}>{cols.map(key=><td key={key}>{row[key]==null?bt("Unavailable"):typeof row[key]==="boolean"?fieldLabel(row[key]):show(row[key])}</td>)}</tr>)}</tbody></table></div></section>
}
function Result({value,mode}){
  const {t:bt,field:fieldLabel}=useI18n('biSuite')
  const list=Array.isArray(value)?value:[value.optimization??value]
  return <section className="panel ap-results"><h2>{bt("Recommended decision")}</h2>{list.length>1&&<section className="ap-block"><h3>{bt("Cost and coverage comparison")}</h3>{list.map((p,i)=>p.totalCost==null?null:<div className="ap-inventory-bars" key={i}><div><span>{bt("Strategy")+" "}{i+1}{" "+bt("cost (EGP)")}</span><progress aria-label={bt("Strategy cost")} max={Math.max(1,...list.map(x=>x.totalCost??0))} value={p.totalCost}/><b>{show(p.totalCost)}</b></div><div><span>{bt("Coverage score")}</span><progress aria-label={bt("Strategy coverage")} max={Math.max(1,...list.map(x=>x.totalCoverage??0))} value={p.totalCoverage}/><b>{show(p.totalCoverage)}</b></div></div>)}</section>}{value.forecast&&<p className="ap-notice">{value.forecast.product.name} | {fieldLabel(value.forecast.result.status)} | {fieldLabel(value.forecast.result.confidence)} | {bt(value.forecast.result.selectedModel||"Unavailable")} | {show(value.forecast.result.total)} {value.forecast.product.unit}{" "+bt("predicted issues.")+" "}{value.forecast.limitations.map(note=>bt(note)).join(' ')}</p>}
    {list.map((plan,i)=>!plan.solver?<p key={i}>{bt("Forecast unavailable for planning. Review data quality.")}</p>:<section className="ap-block" key={i}>
      {list.length>1&&<h3>{bt("Strategy")+" "}{i+1}</h3>}<p className="ap-status" role="status">{fieldLabel(plan.solver.status)} | {bt(plan.solver.message)}</p>
      {plan.totalCost!=null&&<dl className="ap-kpis">{(mode==='load'?[['Modeled benefit',plan.totalContribution]]:mode==='transport'?[['Modeled cost (EGP)',plan.totalCost]]:mode==='assignment'?[['Modeled cost (EGP)',plan.totalCost],['Task priority score',plan.totalCoverage]]:[['Modeled cost (EGP)',plan.totalCost],['Contribution / benefit',plan.totalContribution],['Coverage score',plan.totalCoverage]]).map(([name,n])=><div key={name}><dt>{bt(name)}</dt><dd>{show(n)}</dd></div>)}</dl>}
      <Table title={bt("Allocation and exclusions (zero quantity)")} rows={plan.decisions}/><Table title={bt("Constraint utilization")} rows={plan.solver.constraints}/>
      <div className="ap-inventory-bars">{plan.solver.constraints.filter(row=>row.upper>0&&row.activity>=0&&row.activity<=row.upper&&/^(Resource|Weight|Volume|Workload|Stock|Task count)/.test(row.name)).map(row=><div key={row.name}><span>{row.name}</span><progress aria-label={row.name} max={row.upper} value={row.activity}/><b>{show(row.activity)} / {show(row.upper)}</b></div>)}</div>
      {plan.solver.comparison&&<Table title={bt("Comparable baseline")} rows={[plan.solver.comparison]}/>}<ul>{plan.solver.warnings.map(w=><li key={w}>{bt(w)}</li>)}</ul></section>)}
  </section>
}
export function ResourcePlanningPage(){
  const {t:bt}=useI18n('biSuite')
  const [params]=useSearchParams();const context=useLocation().state?.resourceContext
  const initial=Object.hasOwn(modes,params.get('resource'))?params.get('resource'):'capacity'
  const initialCompare=initial==='strategies'&&params.get('compare')==='capacity'?'capacity-compare':'strategies'
  const [compareMode,setCompareMode]=useState(initialCompare)
  const [mode,setMode]=useState(initial),[form,setForm]=useState(()=>{const draft=blank(reference(initial==='strategies'?initialCompare:initial));if(initial==='capacity'&&context?.quantity!=null){draft.resources=[{name:'Labor',unit:'hours',capacity:null}];draft.activities=[{...draft.activities[0],name:context.product||'Planned quantity',unit:context.unit,domain:'LOTS',eligible:true,minimum:0,maximum:context.quantity,multiple:1,coverage:1}];draft.minimumCoverage=context.quantity}return draft}),[result,setResult]=useState(null),[error,setError]=useState(''),[busy,setBusy]=useState(false)
  const [synthetic,setSynthetic]=useState(false),[advanced,setAdvanced]=useState(false),[raw,setRaw]=useState(''),[evidence,setEvidence]=useState(null),[options,setOptions]=useState(null)
  const [product,setProduct]=useState(params.get('productId')||''),[site,setSite]=useState(params.get('warehouseId')||''),[source,setSource]=useState(params.get('forecast')==='true'?'FORECAST':'ERP')
  const [linked,setLinked]=useState(false),[bindings,setBindings]=useState([]),[vehicles,setVehicles]=useState([]),[vehicleId,setVehicleId]=useState(''),[drivers,setDrivers]=useState([]);const request=useRef(null)
  useEffect(()=>{const controller=new AbortController();apiRequest('/inventory/forecast/options',{signal:controller.signal}).then(setOptions).catch(()=>{});return()=>{controller.abort();request.current?.abort()}},[])
  useEffect(()=>{const controller=new AbortController();if(mode==='load')apiRequest('/vehicles',{signal:controller.signal}).then(setVehicles).catch(()=>{});if(mode==='assignment')apiRequest('/delivery-plans/drivers',{signal:controller.signal}).then(setDrivers).catch(()=>{});return()=>controller.abort()},[mode])
  function clear(){request.current?.abort();setBusy(false);setResult(null);setError('')}
  function change(next){clear();setForm(next);setRaw(JSON.stringify(next,null,2))}
  function switchMode(next){clear();setMode(next);setCompareMode('strategies');setSynthetic(false);setLinked(false);setBindings([]);setVehicleId('');setAdvanced(false);setForm(blank(reference(next)))}
  async function importProduct(){
    clear();if(!product||!site){setError('Choose a product and warehouse.');return}
    const controller=new AbortController();request.current=controller;setBusy(true)
    try{const data=await apiRequest('/optimization/procurement/context/'+product,{signal:controller.signal});const stock=data.stock.find(row=>row.id===site)
      if(stock?.available==null)throw new Error('Warehouse availability is unavailable.')
      if(controller.signal.aborted)return
      setEvidence({...data,selected:stock});setSynthetic(false);setLinked(true)
      if(mode==='transport'){
        const binding={productId:product,warehouseId:site,origin:stock.name,product:data.sku}
        const prior=bindings.filter(row=>row.productId!==product||row.warehouseId!==site)
        setBindings([...prior,binding])
        const existing=bindings.length?form:{...blank(reference('transport')),products:[],stocks:[]}
        setForm({...existing,products:existing.products.some(p=>p.name===data.sku)?existing.products:[...existing.products,{name:data.sku,unit:data.unit,integer:data.integer,weight:null,volume:null}],stocks:[...existing.stocks.filter(s=>s.origin!==stock.name||s.product!==data.sku),{origin:stock.name,product:data.sku,available:stock.available}]})
        return
      }
      const activity={...blank(referenceCapacity().activities[0]),name:data.name,unit:data.unit,domain:data.integer?'LOTS':'CONTINUOUS',eligible:true,minimum:0,maximum:Math.min(stock.available,context?.quantity??stock.available),multiple:1,use:{Labor:null}}
      setForm({...blank(referenceCapacity()),resources:[{name:'Labor',unit:'hours',capacity:null}],activities:[activity],objective:'CONTRIBUTION'});setRaw('')
    }catch(cause){if(!controller.signal.aborted)setError(cause.message)}finally{if(!controller.signal.aborted)setBusy(false)}
  }
  async function measuredProduct(id){
    clear();if(!id||!vehicleId)return;const controller=new AbortController();request.current=controller;setBusy(true)
    try{const p=await apiRequest('/products/'+id,{signal:controller.signal});if(!p.dispatchDimensionsVerified||!(p.weight>0)||!(p.volume>0))throw new Error('Verified product dimensions are unavailable. Enter explicit hypothetical measurements instead.');if(controller.signal.aborted)return
      change({...form,items:[...form.items.filter(row=>row.name),{productId:p.id,name:p.sku,unit:p.unitName,indivisible:true,eligible:true,quantity:null,weight:p.weight,volume:p.volume,benefit:null}]})
    }catch(cause){if(!controller.signal.aborted)setError(cause.message)}finally{if(!controller.signal.aborted)setBusy(false)}
  }
  async function solve(event){
    event.preventDefault();clear();const controller=new AbortController();request.current=controller;setBusy(true)
    try{let body=advanced?JSON.parse(raw):form,path=mode==='strategies'&&compareMode!=='strategies'?'compare':mode
      if(vehicleId&&mode==='load'){path='erp-load';body={vehicleId,assumptions:body.items.filter(row=>!row.productId),measuredItems:body.items.filter(row=>row.productId).map(({productId,name,indivisible,eligible,quantity,benefit})=>({productId,name,indivisible,eligible,quantity,benefit}))}}
      else if(linked&&mode==='transport'){path='erp-transport';body={plan:body,bindings}}
      else if(linked){path=source==='FORECAST'?'forecast-capacity':'erp-capacity';const activity=body.activities[0].name
        if(source==='FORECAST'){const to=options?.latestHistoryDate;if(!to)throw new Error('Completed forecast history unavailable.');body={forecast:{productId:product,warehouseId:site,from:previousDays(to,89),to,frequency:'DAILY',horizon:30},plan:body,activity}}
        else body={productId:product,warehouseId:site,plan:body,activity}}
      const answer=await apiRequest('/optimization/resources/'+path,{method:'POST',body:JSON.stringify(body),signal:controller.signal});if(!controller.signal.aborted)setResult(answer)
    }catch(cause){if(!controller.signal.aborted)setError(cause.message)}finally{if(!controller.signal.aborted)setBusy(false)}
  }
  return <div className="page-enter ap-workspace rp-workspace"><header className="workspace-heading"><div><h1>{bt("Resource and capacity planning")}</h1><p>{bt("Review advisory decisions using verified constraints and explicit assumptions.")}</p></div><Link to="/operations-research" className="secondary-button">{bt("Decision Intelligence")}</Link></header>
    <nav className="decision-objectives">{Object.entries(modes).map(([key,name])=><button key={key} type="button" aria-pressed={mode===key} onClick={()=>switchMode(key)}>{bt(name)}</button>)}</nav>
    <form className="panel ap-form" onSubmit={solve}><div className="ap-block-heading"><h2>{bt(modes[mode])}</h2><button type="button" className="secondary-button" onClick={()=>{clear();setLinked(false);setBindings([]);setVehicleId('');setEvidence(null);setSynthetic(true);change(reference(mode==='strategies'?compareMode:mode))}}>{bt("Load synthetic reference")}</button></div>
      {mode==='strategies'&&<div className="ap-context"><label>{bt("Comparison method")}<select value={compareMode} onChange={e=>{clear();setCompareMode(e.target.value);setForm(blank(reference(e.target.value)));setSynthetic(false);setAdvanced(false)}}><option value="strategies">{bt("Coverage thresholds")}</option><option value="capacity-compare">{bt("Compare capacity and cost scenarios")}</option><option value="transport-compare">{bt("Compare distribution scenarios")}</option></select></label><p>{bt("Use up to three explicit alternatives. Each scenario is recalculated under its own hard constraints. Compare individual results, including infeasible alternatives.")}</p></div>}
      {mode==='load'&&<div className="ap-context"><label>{bt("Vehicle load limits")}<select value={vehicleId} onChange={e=>{clear();setVehicleId(e.target.value);if(!e.target.value)change({...form,items:form.items.map(({productId,...item})=>({...item,weight:productId?null:item.weight,volume:productId?null:item.volume}))});const vehicle=vehicles.find(v=>v.id===e.target.value);if(vehicle)change({...form,weightCapacity:vehicle.capacity,volumeCapacity:vehicle.volumeCapacityM3})}}><option value="">{bt("Explicit capacity assumptions")}</option>{vehicles.filter(v=>v.active&&v.capacityUnit?.toLowerCase()==='kg'&&v.capacity>0&&v.volumeCapacityM3>0).map(v=><option key={v.id} value={v.id}>{v.registrationNumber} | {v.capacity}{" "+bt("kg /")+" "}{v.volumeCapacityM3} m3</option>)}</select></label>{vehicleId&&<label>{bt("Import verified product dimensions")}<select value="" onChange={e=>measuredProduct(e.target.value)}><option value="">{bt("Choose product")}</option>{options?.products.map(p=><option key={p.id} value={p.id}>{p.sku} | {p.name}</option>)}</select></label>}<p>{bt("Vehicle limits and imported dimensions are revalidated on solve. Enter quantity and modeled benefit. Shipment readiness and booking remain outside this advisory plan.")}</p></div>}
      {mode==='assignment'&&drivers.length>0&&<div className="ap-context"><label>{bt("Import a known driver")}<select value="" onChange={e=>{const driver=drivers.find(d=>d.id===e.target.value);if(driver)change({...form,teams:[...form.teams.filter(t=>t.name),{name:driver.name,capacity:null,maximumTasks:null}]})}}><option value="">{bt("Choose driver; availability is hypothetical")}</option>{drivers.map(d=><option value={d.id} key={d.id}>{d.name}</option>)}</select></label><p>{bt("Enter availability, workload and task eligibility. Driver booking controls are outside this advisory plan.")}</p></div>}
      {['capacity','transport'].includes(mode)&&<div className="ap-context"><label>{bt("Product")}<select value={product} onChange={e=>{clear();if(mode==='capacity'){setLinked(false);setEvidence(null)}setProduct(e.target.value)}}><option value="">{bt("Choose product")}</option>{options?.products.map(p=><option value={p.id} key={p.id}>{p.sku} | {p.name}</option>)}</select></label><label>{bt("Warehouse")}<select value={site} onChange={e=>{clear();if(mode==='capacity'){setLinked(false);setEvidence(null)}setSite(e.target.value)}}><option value="">{bt("Choose warehouse")}</option>{options?.warehouses.map(w=><option value={w.id} key={w.id}>{w.name}</option>)}</select></label>{mode==='capacity'&&<label>{bt("Demand basis")}<select value={source} onChange={e=>{clear();setSource(e.target.value)}}><option value="ERP">{bt("Current available stock")}</option><option value="FORECAST">{bt("Fresh evaluated forecast")}</option></select></label>}<button type="button" className="secondary-button" disabled={busy||!product||!site} onClick={importProduct}>{bt("Use authorized product context")}</button></div>}
      {evidence&&<p className="ap-notice">{evidence.sku} | {evidence.selected.name}{" "+bt("| available")+" "}{show(evidence.selected.available)} {evidence.unit}{" "+bt("| read")+" "}{evidence.generatedAt}{bt(". Stock revalidated on solve.")}</p>}
      {bindings.length>0&&<p className="ap-notice">{bindings.length}{" "+bt("authorized product/site stock rows will be revalidated. Route, dimensions and demand remain explicit assumptions.")}</p>}
      {context&&<p className="ap-notice">{context.label} | {show(context.quantity)} {context.unit}{bt(". Hypothetical planning input.")}</p>}
      <p className="ap-note">{bt(synthetic?'Synthetic reference assumptions.':linked?'ERP-linked stock bounds.':'Explicit hypothetical assumptions.')+' '}{bt("Enter all costs, capacity and eligibility. Coverage coefficients must use one documented common score. Load planning uses aggregate weight and volume. Operational scheduling remains advisory.")}</p>
      <button type="button" className="secondary-button" onClick={()=>{clear();setRaw(JSON.stringify(form,null,2));setAdvanced(!advanced)}}>{advanced?bt("Business input controls"):bt("Advanced Optimization")}</button>
      {advanced?<label>{bt("Typed structured scenario")}<textarea rows={18} value={raw} onChange={e=>{clear();setRaw(e.target.value)}}/></label>:<Editor keyName="scenario" value={form} example={reference(mode==='strategies'?compareMode:mode)} onChange={change}/>}
      <button className="primary-button" disabled={busy}>{busy?bt("Calculating..."):bt("Calculate recommended decision")}</button>
    </form>{error&&<p className="module-error" role="alert">{bt(error)}</p>}{result&&<Result value={result} mode={mode}/>}
  </div>
}
