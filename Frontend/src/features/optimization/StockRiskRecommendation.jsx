import { useI18n } from '../../i18n/LocaleProvider'
import {useEffect,useRef,useState} from 'react'
import {apiRequest} from '../../services/api'
import {Link} from 'react-router-dom'
import './riskPlanning.css'

export function StockRiskRecommendation({productId,warehouseId}){
  const {t:tr,error:localError}=useI18n('operations')
  const [open,setOpen]=useState(false),[context,setContext]=useState(null),[site,setSite]=useState(warehouseId||''),[error,setError]=useState(''),[busy,setBusy]=useState(false),[result,setResult]=useState(null)
  const [demand,setDemand]=useState(['','','']),[probability,setProbability]=useState(['','','']),[days,setDays]=useState('30')
  const request=useRef(null)
  useEffect(()=>{if(!open)return;const c=new AbortController();apiRequest('/optimization/procurement/context/'+productId,{signal:c.signal}).then(data=>{if(!c.signal.aborted)setContext(data)}).catch(cause=>{if(!c.signal.aborted)setError(cause.message)});return()=>{c.abort();request.current?.abort()}},[open,productId])
  function clear(){request.current?.abort();setResult(null);setError('');setBusy(false)}
  async function calculate(event){
    event.preventDefault();clear();const stock=context.stock.find(row=>row.id===site);if(stock?.available==null){setError('Choose warehouse with known availability.');return}
    if(probability.some(v=>v==='')&&!probability.every(v=>v==='')){setError('Enter all probabilities or omit all.');return}
    const names=['Base','Favorable','Adverse'];const plan={unit:context.unit,integer:context.integer,openingAvailable:stock.available,suppliers:[],fixedOrders:{},scenarios:names.map((name,i)=>({name,probability:probability[i]===''?null:Number(probability[i]),demand:Number(demand[i]),budget:0,storage:0,horizonDays:Number(days),terms:{},contributionPerServedUnit:0}))}
    const c=new AbortController();request.current=c;setBusy(true)
    try{const answer=await apiRequest('/optimization/risk/erp-stress',{method:'POST',body:JSON.stringify({productId,warehouseId:site,plan}),signal:c.signal});if(!c.signal.aborted)setResult(answer)}catch(cause){if(!c.signal.aborted)setError(cause.message)}finally{if(!c.signal.aborted)setBusy(false)}
  }
  return <section className="ap-block risk-inline"><button className="secondary-button" type="button" aria-expanded={open} onClick={()=>{clear();setOpen(!open)}}>{tr("Stockout exposure")}</button>{open&&<div className="ap-form"><h3>{tr("Assess inventory protection")}</h3><p className="ap-note">{tr("Compare demand with revalidated sellable availability and known commitments. This stock-only assessment assumes no replenishment or additional spending, and evaluates shortage only. Probabilities are optional user assumptions.")}</p>
    {!context&&!error&&<p role="status">{tr("Reading authorized stock...")}</p>}
    {context&&<form onSubmit={calculate}><div className="ap-fields"><label>{tr("Warehouse")}<select value={site} onChange={e=>{clear();setSite(e.target.value)}} required><option value="">{tr("Choose warehouse")}</option>{context.stock.map(row=><option key={row.id} value={row.id} disabled={row.available==null}>{row.name}</option>)}</select></label><label>{tr("Horizon days")}<input type="number" min="1" max="365" value={days} onChange={e=>{clear();setDays(e.target.value)}} required/></label>
      {['Base','Favorable','Adverse'].map((name,i)=><div key={name}><label>{tr(name)}{" "+tr("demand (")}{context.unit})<input name={'demand-'+i} type="number" min="0" step="any" value={demand[i]} onChange={e=>{clear();setDemand(demand.map((v,j)=>j===i?e.target.value:v))}} required/></label><label>{tr("Probability (optional)")}<input name={'probability-'+i} type="number" min="0" max="1" step="any" value={probability[i]} onChange={e=>{clear();setProbability(probability.map((v,j)=>i===j?e.target.value:v))}}/></label></div>)}</div><button className="primary-button" disabled={busy}> {busy?tr("Evaluating..."):tr("Calculate stockout exposure")}</button></form>}
    {error&&<p className="module-error" role="alert">{localError(error)}</p>}{result&&<div className="ap-notice" role="status"><b>{tr("Available")+" "}{result.plan.openingAvailable} {result.plan.unit}</b>{" "+tr("| Worst modeled shortage")+" "}{result.stress.worstUnmet} {result.plan.unit}{result.stress.exact&&<p>{tr("Conditional shortage probability")+" "}{Math.round(result.stress.exact.shortageProbability*10000)/100}{tr("% | Expected unmet demand")+" "}{result.stress.exact.expectedUnmet} {result.plan.unit}</p>}<ul>{result.stress.outcomes.map(row=><li key={row.scenario}>{row.scenario}: {row.demand}{" "+tr("demand,")+" "}{row.unmet}{" "+tr("unmet")}</li>)}</ul></div>}
    <Link className="secondary-button" to={'/operations-research?'+new URLSearchParams({risk:'stress',productId,warehouseId:site})} state={result?{riskContext:{label:'Stock-only exposure carried forward. Add supplier terms, budget and space before optimizing purchases.',plan:result.plan}}:undefined}>{tr("Review risk-aware purchase alternatives")}</Link>
  </div>}</section>
}

export function RedistributionRiskReview({base,transfers}){
  const {t:tr,error:localError}=useI18n('operations')
  const [open,setOpen]=useState(false),[demands,setDemands]=useState(()=>Object.fromEntries(base.sites.map(row=>[row.name,row.demand]))),[capacity,setCapacity]=useState('1'),[cost,setCost]=useState('1'),[result,setResult]=useState(null),[error,setError]=useState(''),[busy,setBusy]=useState(false)
  const request=useRef(null)
  useEffect(()=>()=>request.current?.abort(),[])
  function clear(){request.current?.abort();setBusy(false);setError('');setResult(null)}
  async function calculate(event){event.preventDefault();clear();const c=new AbortController();request.current=c;setBusy(true)
    const scenarios=[{name:'Base',demand:Object.fromEntries(base.sites.map(row=>[row.name,row.demand])),laneCapacityFactor:1,transportCostFactor:1},{name:'Adverse',demand:demands,laneCapacityFactor:Number(capacity),transportCostFactor:Number(cost)}]
    try{const answer=await apiRequest('/optimization/risk/redistribution',{method:'POST',body:JSON.stringify({base,fixedTransfers:transfers,scenarios}),signal:c.signal});if(!c.signal.aborted)setResult(answer)}catch(cause){if(!c.signal.aborted)setError(cause.message)}finally{if(!c.signal.aborted)setBusy(false)}
  }
  return <section className="ap-block"><button type="button" className="secondary-button" aria-expanded={open} onClick={()=>{clear();setOpen(!open)}}>{tr("Stress-test these transfers")}</button>{open&&<form className="ap-form" onSubmit={calculate}><p className="ap-note">{tr("Fixed transfer plan with hypothetical demand, route capacity and cost changes.")}</p><div className="ap-fields">{base.sites.map(row=><label key={row.name}>{row.name}{" "+tr("adverse demand")}<input type="number" min="0" step="any" required value={demands[row.name]??''} onChange={e=>{clear();setDemands({...demands,[row.name]:e.target.value===''?null:Number(e.target.value)})}}/></label>)}<label>{tr("Lane capacity multiplier")}<input required type="number" min="0" step="any" value={capacity} onChange={e=>{clear();setCapacity(e.target.value)}}/></label><label>{tr("Transport cost multiplier")}<input required type="number" min="0" step="any" value={cost} onChange={e=>{clear();setCost(e.target.value)}}/></label></div><button className="primary-button" disabled={busy}>{tr("Calculate transfer exposure")}</button>{error&&<p role="alert">{localError(error)}</p>}{result&&<div className="ap-notice" role="status">{result.outcomes.map(row=><p key={row.scenario}>{row.scenario}{" "+tr("| remaining shortage")+" "}{row.projectedShortage} {base.unit}{" "+tr("| cost EGP")+" "}{row.transferCost} {row.sourceBufferViolated?tr("| Source buffer violated"):''} {row.routeCapacityViolated?tr("| Lane capacity violated"):''}</p>)}</div>}</form>}</section>
}
