import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { Link, useSearchParams, useLocation } from 'react-router-dom'
import { apiRequest } from '../../services/api'
import { previousDays } from '../modules/forecastPresentation'
import './advancedProcurement.css'
import { RedistributionRiskReview } from './StockRiskRecommendation'
import { riskFromPurchase } from './riskInputs'

const endpoint='/optimization/procurement'
const modes={eoq:'Optimize purchase quantity',supplier:'Choose suppliers / allocate budget',periods:'Plan future replenishment',rebalance:'Redistribute warehouse stock'}
const number=(key,label,optional=false)=>[key,label,'number',optional]
const string=(key,label,optional=false)=>[key,label,'text',optional]
const specs={
  eoq:[number('annualDemand','Annual demand'),number('orderingCost','Ordering cost / order'),number('holdingCost','Annual holding / unit'),
    number('minimum','Minimum order'),number('multiple','Order multiple'),number('maximum','Maximum order',true),number('storageCapacity','Lot storage capacity',true),
    number('orderBudget','Budget per order (EGP)',true),number('safetyStock','Explicit safety stock',true),number('leadDays','Lead days',true),number('baseline','Baseline order size',true),
    ['discount','Pricing rule',['ALL_UNITS','INCREMENTAL']]],
  supplier:[number('budget','Total purchasing budget (EGP)',true),number('storageCapacity','Remaining storage in common units',true),number('deadlineDays','Delivery deadline (days)',true),number('minimumActiveSuppliers','Minimum suppliers (one product)',true)],
  periods:[string('unit','Quantity unit'),number('openingAvailable','Opening available inventory'),number('leadPeriods','Purchase lead time (periods)'),
    number('unitCost','Unit purchasing price'),number('holdingPerPeriod','Holding cost / unit / period'),number('orderingCost','Fixed order charge'),
    number('minimum','Minimum lot'),number('multiple','Purchase multiple'),number('storageCapacity','Maximum ending inventory',true),
    number('endingBuffer','Required final buffer'),number('budget','Order budget',true),['demandIncludesCommitments','Demand includes confirmed commitments','check']],
  rebalance:[string('unit','Quantity unit'),['integer','Whole-unit transfers','check']],
}
const rows={
  tiers:[number('from','Threshold quantity'),number('unitCost','Unit price (EGP)')],
  products:[string('name','Product'),string('unit','Quantity unit'),number('demand','Required demand'),number('available','Available'),number('storagePerUnit','Common storage / unit',true)],
  offers:[string('supplier','Supplier'),string('product','Product'),['eligible','Eligible for this plan','check'],number('unitCost','Unit price'),
    number('transportPerUnit','Transport / unit'),number('fixedOrderCost','Fixed charge'),number('capacity','Maximum supply'),number('minimum','Minimum lot'),number('multiple','Order multiple'),number('leadDays','Lead days',true),string('paymentTerms','Payment terms',true),string('provenance','Cost provenance')],
  periods:[string('label','Period label'),number('demand','Expected demand'),number('confirmedUnreserved','Unreserved confirmed demand'),number('authorizedIncoming','Authorized scheduled receipts'),number('purchaseCapacity','Purchase capacity')],
  sites:[string('name','Warehouse'),number('available','Current available'),number('demand','Demand target'),number('authorizedIncoming','Authorized incoming'),number('buffer','Required buffer')],
  lanes:[string('source','Source'),string('destination','Destination'),number('cost','Transfer cost / unit'),number('capacity','Maximum transfer')],
}
const sections={eoq:['tiers'],supplier:['products','offers'],periods:['periods'],rebalance:['sites','lanes']}
const empty=fields=>Object.fromEntries(fields.map(([key, ,type])=>[key,type==='check'?false:Array.isArray(type)?type[0]:null]))
function fresh(mode){
  return {...empty(specs[mode]),...(mode==='periods'?{demandIncludesCommitments:true}:{}),...(mode==='rebalance'?{integer:true}:{}),
    ...Object.fromEntries(sections[mode].map(key=>[key,[empty(rows[key])]]))}
}
function example(mode){
  if(mode==='eoq')return {...fresh(mode),annualDemand:10000,orderingCost:100,holdingCost:2,minimum:300,multiple:100,
    maximum:1200,storageCapacity:1000,orderBudget:10000,tiers:[{from:0,unitCost:5},{from:800,unitCost:4.8}],baseline:500}
  if(mode==='supplier')return {...fresh(mode),budget:6000,products:[{name:'Water',unit:'EA',demand:500,available:0,storagePerUnit:1}],
    offers:[['A',8,200],['B',10,400],['C',12,500]].map(([supplier,unitCost,capacity])=>({supplier,product:'Water',eligible:true,
      unitCost,transportPerUnit:0,fixedOrderCost:0,capacity,minimum:0,multiple:1,leadDays:3,paymentTerms:'Assumed reference',provenance:'Synthetic reference'}))}
  if(mode==='periods')return {...fresh(mode),unit:'EA',openingAvailable:10,leadPeriods:1,unitCost:2,holdingPerPeriod:1,orderingCost:3,
    minimum:0,multiple:1,storageCapacity:20,endingBuffer:0,budget:100,periods:[{label:'Week 1',demand:10,confirmedUnreserved:5,authorizedIncoming:0,purchaseCapacity:20},
      {label:'Week 2',demand:15,confirmedUnreserved:5,authorizedIncoming:5,purchaseCapacity:20},{label:'Week 3',demand:10,confirmedUnreserved:0,authorizedIncoming:0,purchaseCapacity:20}]}
  return {...fresh(mode),unit:'EA',integer:true,sites:[{name:'A',available:100,demand:20,authorizedIncoming:0,buffer:30},
    {name:'B',available:5,demand:80,authorizedIncoming:10,buffer:5}],lanes:[{source:'A',destination:'B',cost:2,capacity:40}]}
}
const fmt=new Intl.NumberFormat('en-EG',{maximumFractionDigits:4})
const display=v=>v==null?'—':typeof v==='number'?fmt.format(v):String(v)
function Field({field,value,change,disabled=false}){
  const {t:bt,field:fieldLabel}=useI18n('biSuite')
  const [key,label,type,optional]=field
  return <label className={type==='check'?'ap-check':''}>{bt(label)}
    {Array.isArray(type)?<select name={key} value={value} disabled={disabled} onChange={e=>change(key,e.target.value)}>
      {type.map(option=><option key={option} value={option}>{fieldLabel(option)}</option>)}</select>
      :type==='check'?<input type="checkbox" name={key} checked={!!value} onChange={e=>change(key,e.target.checked)} disabled={disabled}/>
        :<input name={key} type={type} value={value??''} required={!optional&&!disabled} disabled={disabled}
          step={type==='number'?'any':undefined} min={type==='number'?0:undefined} maxLength={type==='text'?80:undefined}
          onChange={e=>change(key,e.target.value===''?null:type==='number'?Number(e.target.value):e.target.value)}/>}
  </label>
}
function DataTable({title,rows:items}){
  const {t:bt,field:fieldLabel}=useI18n('biSuite')
  if(!items?.length)return null
  const fields=Object.keys(items[0])
  return <section className="ap-block"><h3>{bt(title)}</h3><div className="table-scroll" tabIndex={0} role="region" aria-label={bt(title)}>
    <table className="data-table"><thead><tr>{fields.map(field=><th key={field}>{fieldLabel(field)}</th>)}</tr></thead>
      <tbody>{items.map((item,index)=><tr key={index}>{fields.map(field=><td key={field}>{item[field]==null?bt("Unavailable"):typeof item[field]==="boolean"?fieldLabel(item[field]):display(item[field])}</td>)}</tr>)}</tbody></table>
  </div></section>
}
function Result({result,mode,form}){
  const {t:bt,field:fieldLabel}=useI18n('biSuite')
  const forecast=result.forecast
  const data=forecast?result.optimization:result
  const solved=data?.solver||data
  const entries=Object.entries(data||{}).filter(([,v])=>typeof v==='number'||v===null)
  const comparison=mode==='eoq'&&data?.baseline&&data?.recommended?[data.baseline.totalAnnual,data.recommended.totalAnnual]:
    mode==='rebalance'&&data?.baselineShortage!=null?[data.baselineShortage,data.remainingShortage]:
    solved?.comparison?[solved.comparison.baselineObjective,solved.objective]:null
  const evaluated=forecast?.result.models?.find(model=>model.name===forecast.result.selectedModel)
  return <section className="panel ap-results" aria-label={bt("Advanced planning results")}>
    <h2>{bt("Verified advisory result")}</h2>
    {forecast&&<p className="ap-notice">{bt("Forecast source ·")+" "}{forecast.product.name} · {fieldLabel(forecast.result.status)} · {fieldLabel(forecast.result.confidence)} · {bt(forecast.result.selectedModel||'Model unavailable')} · {forecast.target}{" "+bt("· generated")+" "}{result.generatedAt}</p>}
    {!data?<p role="status">{bt("The selected forecast is unavailable or limited. Supply a clearly labeled manual planning assumption or improve history.")}</p>:<>
      <p role="status" className="ap-status">{fieldLabel(solved.status)} · {bt(solved.message)}</p>
      <dl className="ap-kpis">{(mode==='eoq'&&data.recommended?Object.entries(data.recommended):entries).map(([key,value])=><div key={key}><dt>{fieldLabel(key)}</dt><dd>{value==null?bt('Unavailable'):display(value)}</dd></div>)}</dl>
      {mode==='eoq'&&<><p>{bt("Unconstrained EOQ:")+" "}{display(data.unconstrained)}{" "+bt("· Savings:")+" "}{display(data.savings)}{" "+bt("· Reorder point:")+" "}{display(data.reorderPoint)}</p>
        {data.baseline&&<DataTable title={bt("Comparable baseline")} rows={[data.baseline]}/>}
        {data.utilization&&<DataTable title={bt("Constraint utilization")} rows={[data.utilization]}/>}</>}
      {solved.objective!=null&&mode!=='eoq'&&<p className="ap-notice">{bt("Total modeled objective · EGP")+" "}{display(solved.objective)}{solved.comparison&&' · '+bt('Savings')+' EGP '+display(solved.comparison.improvement)}</p>}
      {comparison&&comparison.every(Number.isFinite)&&<section className="ap-block ap-inventory-bars" aria-label={bt("Baseline and optimized comparison")}>
        <h3>{bt(mode==='rebalance'?'Remaining shortage comparison':'Comparable cost (EGP)')}</h3>
        {comparison.map((value,index)=><div key={index}><span>{bt(index?'Optimized':'Baseline')}</span><progress aria-label={bt(index?'Optimized':'Baseline')} max={Math.max(1,...comparison)} value={value}/><b>{display(value)}</b></div>)}
      </section>}
      <DataTable title={bt("Selected supplier orders")} rows={data.orders}/>{data.orders?.length>0&&new Set(data.orders.map(row=>row.product)).size===1&&<Link className="secondary-button" to="/operations-research?resource=capacity" state={{resourceContext:{quantity:data.orders.reduce((sum,row)=>sum+row.quantity,0),unit:data.orders[0].unit,label:'Phase 1 purchase plan - hypothetical capacity evaluation',product:data.orders[0].product}}}>{bt("Evaluate this purchase plan against capacity")}</Link>}{mode==='supplier'&&form.products.length===1&&data.orders?.length>0&&<Link className="secondary-button" to="/operations-research?risk=stress" state={{riskContext:{plan:riskFromPurchase(form,data.orders)}}}>{bt("Stress-test this purchase plan")}</Link>}<DataTable title={bt("Purchasing schedule")} rows={data.schedule}/>
      {data.schedule?.length>0&&<div className="ap-inventory-bars" aria-label={bt("Projected ending inventory by period")}>
        {data.schedule.map(row=><div key={row.period}><span>{row.period}</span><progress max={Math.max(1,...data.schedule.map(item=>item.endingInventory))} value={row.endingInventory}/><b>{display(row.endingInventory)}</b></div>)}</div>}
      <DataTable title={bt("Suggested transfers")} rows={data.transfers}/>{mode==='rebalance'&&data.transfers?.length>0&&<RedistributionRiskReview base={{unit:form.unit,integer:form.integer,sites:form.sites.map(({name,available,demand,authorizedIncoming,buffer})=>({name,available,demand,authorizedIncoming,buffer})),lanes:form.lanes}} transfers={data.transfers}/>}<DataTable title={bt("Projected warehouse balances")} rows={data.balances}/>
      {solved.comparison&&<DataTable title={bt("Verified feasible baseline")} rows={[solved.comparison]}/>}
      <DataTable title={bt("Constraint utilization")} rows={solved.constraints}/>
      {!!solved.warnings?.length&&<ul>{solved.warnings.map(note=><li key={note}>{bt(note)}</li>)}</ul>}
      <details open><summary>{bt("Planning assumptions and limits")}</summary><ul>{data.assumptions?.map(note=><li key={note}>{bt(note)}</li>)}</ul></details>
    </>}
    {forecast&&<details><summary>{bt("Forecast evidence")}</summary>
      <p>{forecast.warehouses.map(warehouse=>warehouse.name).join(', ')} | {forecast.product.unit}{" "+bt("| History")+" "}{forecast.result.fitFrom||bt("Unavailable")}{" "+bt("to")+" "}{forecast.result.fitThrough||bt("Unavailable")}{" "+bt("| Forecast")+" "}{forecast.result.forecast?.[0]?.date||bt("Unavailable")}{" "+bt("to")+" "}{forecast.result.forecast?.at(-1)?.through||bt("Unavailable")}</p>
      {evaluated&&<p>{bt("Evaluation | MAE")+" "}{display(evaluated.mae)}{" "+bt("| RMSE")+" "}{display(evaluated.rmse)}{" "+bt("| WAPE")+" "}{display(evaluated.wape)}%</p>}
      <p>{bt("History quality:")+" "}{forecast.quality.observedDays}{" "+bt("observed,")+" "}{forecast.quality.missingDays}{" "+bt("missing. Confirmed unreserved:")+" "}{display(forecast.commitments.unreservedDemand)}{bt(". Authorized incoming:")+" "}{display(forecast.commitments.authorizedIncoming)}.</p>
      <ul>{forecast.limitations.map(note=><li key={note}>{bt(note)}</li>)}</ul>
    </details>}
  </section>
}
export function AdvancedProcurementPage(){
  const {t:bt}=useI18n('biSuite')
  const [params]=useSearchParams()
  const assumption=useLocation().state?.procurementAssumption
  const initial=Object.hasOwn(modes,params.get('procurement'))?params.get('procurement'):'eoq'
  const [mode,setMode]=useState(initial),[form,setForm]=useState(()=>({...fresh(initial),
    ...(initial==='eoq'&&assumption?{annualDemand:assumption.annualDemand}:{})}))
  const [result,setResult]=useState(null),[error,setError]=useState(''),[busy,setBusy]=useState(false)
  const [options,setOptions]=useState(null),[context,setContext]=useState(null)
  const [erpRebalance,setErpRebalance]=useState(false)
  const [product,setProduct]=useState(params.get('productId')||''),[site,setSite]=useState(params.get('warehouseId')||'')
  const [source,setSource]=useState(params.get('forecast')==='true'&&initial==='eoq'?'FORECAST':'MANUAL'),[periodDays,setPeriodDays]=useState(30),[horizon,setHorizon]=useState(30)
  const [baseline,setBaseline]=useState('')
  const request=useRef(null)
  useEffect(()=>{const controller=new AbortController()
    apiRequest('/inventory/forecast/options',{signal:controller.signal}).then(data=>{if(!controller.signal.aborted)setOptions(data)})
      .catch(cause=>{if(!controller.signal.aborted)setError(cause.message)})
    return()=>{controller.abort();request.current?.abort()}
  },[])
  function clear(){request.current?.abort();setBusy(false);setResult(null);setError('')}
  function change(key,value){clear();setForm(current=>({...current,[key]:value}))}
  function switchMode(next){clear();setMode(next);setSource('MANUAL');setForm(fresh(next));setBaseline('');setErpRebalance(false)}
  function resizePeriods(days,countDays){
    clear();setForm(current=>({...current,periods:Array.from({length:Math.ceil(countDays/days)},(_,index)=>
      current.periods[index]||empty(rows.periods))}))
  }
  async function loadContext(){
    clear();setContext(null);setBusy(true)
    const controller=new AbortController();request.current=controller
    try{const next=await apiRequest(endpoint+'/context/'+encodeURIComponent(product),{signal:controller.signal})
      if(!controller.signal.aborted)setContext(next)
    }catch(cause){if(!controller.signal.aborted)setError(cause.message)}
    finally{if(!controller.signal.aborted)setBusy(false)}
  }
  function importStock(){
    if(mode==='rebalance'){
      clear();setErpRebalance(true);setForm(current=>({...current,unit:context.unit,integer:context.integer,
        sites:context.stock.filter(row=>row.available!=null).map(row=>({...empty(rows.sites),name:row.name,available:row.available,
          demand:row.confirmedUnreserved,warehouseId:row.id}))}))
    }
    if(mode==='supplier'){
      const available=context.stock.find(row=>row.id===site)?.available
      clear();setForm(current=>({...current,products:[{...empty(rows.products),name:context.sku,unit:context.unit,available:available??null}],
        offers:context.suppliers.map(row=>({...empty(rows.offers),supplier:row.name.slice(0,80),product:context.sku,unitCost:row.recordedUnitCost,provenance:row.source.slice(0,80)}))}))
    }
  }
  async function solve(event){
    event.preventDefault();clear();setBusy(true)
    const controller=new AbortController();request.current=controller
    try{
      let body={...form},path=mode
      if(mode==='rebalance'&&erpRebalance){
        path='rebalance-erp';body={productId:product,lanes:form.lanes,sites:form.sites.map(row=>({
          warehouseId:row.warehouseId,demand:row.demand,buffer:row.buffer,incoming:row.authorizedIncoming}))}
      }
      if(['supplier','periods'].includes(mode)&&baseline.trim()){
        const values=baseline.split(',').map(part=>part.trim())
        if(values.some(part=>!part||!Number.isFinite(Number(part))))throw new Error('Enter comma-separated baseline quantities.')
        body.baseline=values.map(Number)
      }
      if(source==='FORECAST'){
        if(!site||!product||!options)throw new Error('Choose an authorized product and warehouse.')
        const to=options.latestHistoryDate
        const forecast={productId:product,warehouseId:site,from:previousDays(to,horizon===90?419:89),to,frequency:'DAILY',horizon,
          leadTimeDays:mode==='eoq'?form.leadDays:null}
        path='forecast-'+mode
        body={forecast,constraints:body,...(mode==='periods'?{periodDays}:{})}
      }
      const answer=await apiRequest(endpoint+'/'+path,{method:'POST',body:JSON.stringify(body),signal:controller.signal})
      if(!controller.signal.aborted)setResult(answer)
    }catch(cause){if(!controller.signal.aborted)setError(cause.message)}
    finally{if(!controller.signal.aborted)setBusy(false)}
  }
  return <div className="page-enter ap-workspace">
    <header className="workspace-heading"><div><h1>{bt("Advanced procurement & inventory planning")}</h1><p>{bt("Verified advisory purchasing and stock decisions.")}</p></div><Link to="/operations-research" className="secondary-button">{bt("Decision Intelligence")}</Link></header>
    <nav className="decision-objectives">{Object.entries(modes).map(([key,label])=><button key={key} type="button" aria-pressed={mode===key} onClick={()=>switchMode(key)}>{bt(label)}</button>)}</nav>
    <form onSubmit={solve} className="panel ap-form">
      <div className="ap-block-heading"><h2>{bt("Scenario assumptions")}</h2><button type="button" className="secondary-button"
        onClick={()=>{clear();setSource('MANUAL');setContext(null);setBaseline('');setErpRebalance(false);setForm(example(mode))}}>{bt("Load synthetic reference")}</button></div>
      <div className="ap-context">
        <label>{bt("Product context")}<select value={product} onChange={e=>{clear();setContext(null);setProduct(e.target.value);if(erpRebalance)setForm(fresh(mode));setErpRebalance(false)}}><option value="">{bt("Choose product")}</option>
          {options?.products.map(row=><option key={row.id} value={row.id}>{row.sku} · {row.name}</option>)}</select></label>
        <label>{bt("Warehouse")}<select value={site} onChange={e=>{clear();setSite(e.target.value)}}><option value="">{bt("Choose warehouse")}</option>
          {options?.warehouses.map(row=><option key={row.id} value={row.id}>{row.name}</option>)}</select></label>
        {['supplier','rebalance'].includes(mode)&&<button type="button" className="secondary-button" disabled={!product||busy} onClick={loadContext}>{bt("Read ERP evidence")}</button>}
        {['eoq','periods'].includes(mode)&&<label>{bt("Demand source")}<select value={source} onChange={e=>{clear();setSource(e.target.value);if(e.target.value==='FORECAST'&&mode==='periods')resizePeriods(periodDays,horizon)}}>
          <option value="MANUAL">{bt("Explicit planning assumptions")}</option><option value="FORECAST">{bt("Fresh evaluated forecast")}</option></select></label>}
        {source==='FORECAST'&&<label>{bt("Forecast horizon")}<select value={horizon} onChange={e=>{setHorizon(Number(e.target.value));if(mode==='periods')resizePeriods(periodDays,Number(e.target.value));else clear()}}>{[30,90].map(days=><option key={days} value={days}>{days}{" "+bt("days")}</option>)}</select></label>}
        {source==='FORECAST'&&mode==='periods'&&<label>{bt("Planning periods")}<select value={periodDays} onChange={e=>{setPeriodDays(Number(e.target.value));resizePeriods(Number(e.target.value),horizon)}}><option value={7}>{bt("Weekly")}</option><option value={30}>{bt("Thirty-day")}</option></select></label>}
      </div>
      {context&&<section className="ap-evidence"><p>{context.sku} · {context.name}{" "+bt("· stock read")+" "}{context.generatedAt}</p>
        <DataTable title={bt("Recorded supplier prices (historical, verify eligibility)")} rows={context.suppliers.map(row=>({name:row.name,recordedUnitCost:row.recordedUnitCost,source:row.source}))}/>
        <DataTable title={bt("Current stock evidence")} rows={context.stock.map(row=>({name:row.name,physical:row.physical,reserved:row.reserved,available:row.available,
          confirmedUnreserved:row.confirmedUnreserved,authorizedIncoming:row.authorizedIncoming}))}/>
        <button className="secondary-button" type="button" onClick={importStock}>{bt("Use ERP values as planning inputs")}</button>
      </section>}
      <p className="ap-note">{bt("Enter all required costs and constraints explicitly. Zero is an assumption only when entered. Results are advisory.")}</p>
      {erpRebalance&&<p className="ap-notice">{bt("ERP availability and confirmed commitments are revalidated on solve. Enter modeled incoming amounts no greater than approved authority.")}</p>}
      {mode==='eoq'&&assumption&&<p className="ap-notice">{bt("Hypothetical source ·")+" "}{assumption.label}{bt(". Review assumptions before calculating.")}</p>}
      <div className="ap-fields">{specs[mode].map(field=><Field key={field[0]} field={field} value={form[field[0]]} change={change}
        disabled={source==='FORECAST'&&['annualDemand','unit','openingAvailable'].includes(field[0])}/>)}</div>
      {sections[mode].map(key=><section key={key} className="ap-block"><div className="ap-block-heading"><h3>{bt(key.charAt(0).toUpperCase()+key.slice(1))}</h3>
        <button type="button" className="secondary-button" disabled={source==='FORECAST'&&key==='periods'||erpRebalance&&key==='sites'} onClick={()=>change(key,[...form[key],empty(rows[key])])}>{bt("Add row")}</button></div>
        {form[key].map((row,index)=><div key={index} className="ap-row"><div className="ap-fields">{rows[key].map(field=><Field key={field[0]} field={field} value={row[field[0]]}
          disabled={source==='FORECAST'&&key==='periods'&&['label','demand'].includes(field[0])||erpRebalance&&key==='sites'&&['name','available'].includes(field[0])}
          change={(name,value)=>change(key,form[key].map((item,i)=>i===index?{...item,[name]:value}:item))}/>)}</div>
          {form[key].length>1&&!(source==='FORECAST'&&key==='periods')&&<button className="secondary-button" type="button" onClick={()=>change(key,form[key].filter((_,i)=>i!==index))}>{bt("Remove row")+" "}{index+1}</button>}</div>)}
      </section>)}
      {['supplier','periods'].includes(mode)&&<label>{bt("Optional baseline quantities (comma-separated, row order)")}<input value={baseline} onChange={e=>{clear();setBaseline(e.target.value)}}/></label>}
      <button className="primary-button" disabled={busy}>{bt(busy?'Evaluating…':'Calculate verified plan')}</button>
    </form>
    {error&&<p className="module-error" role="alert">{bt(error)}</p>}
    {result&&<Result result={result} mode={mode} form={form}/> }
  </div>
}
