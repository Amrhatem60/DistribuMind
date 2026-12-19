import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { apiRequest } from '../../services/api'
import { Link } from 'react-router-dom'

// Read-only recommendation in the existing product and inventory workflows.
export function ProductCapacityRecommendation({productId,warehouseId}){
  const {t:tr,error:localError}=useI18n('operations')
  const [open,setOpen]=useState(false),[evidence,setEvidence]=useState(null),[site,setSite]=useState(warehouseId||'')
  const [input,setInput]=useState({cost:'',contribution:'',maximum:'',hours:'',availableHours:'',budget:''})
  const [result,setResult]=useState(null),[error,setError]=useState(''),[busy,setBusy]=useState(false)
  const request=useRef(null)
  useEffect(()=>{
    if(!open)return
    const controller=new AbortController()
    apiRequest('/optimization/procurement/context/'+productId,{signal:controller.signal}).then(data=>{if(!controller.signal.aborted)setEvidence(data)}).catch(cause=>{if(!controller.signal.aborted)setError(cause.message)})
    return()=>{controller.abort();request.current?.abort()}
  },[open,productId])
  function invalidate(){request.current?.abort();setResult(null);setError('');setBusy(false)}
  async function calculate(event){
    event.preventDefault();invalidate();const selected=evidence.stock.find(row=>row.id===site)
    if(selected?.available==null){setError('Choose a warehouse with known available stock.');return}
    const controller=new AbortController();request.current=controller;setBusy(true)
    const activity={name:evidence.sku,unit:evidence.unit,domain:evidence.integer?'LOTS':'CONTINUOUS',eligible:true,minimum:0,maximum:Number(input.maximum),multiple:1,cost:Number(input.cost),fixedCost:0,contribution:Number(input.contribution),coverage:1,use:{Labor:Number(input.hours)}}
    const plan={resources:[{name:'Labor',unit:'hours',capacity:Number(input.availableHours)}],activities:[activity],objective:'CONTRIBUTION',budget:input.budget===''?null:Number(input.budget)}
    try{const answer=await apiRequest('/optimization/resources/erp-capacity',{method:'POST',body:JSON.stringify({productId,warehouseId:site,activity:activity.name,plan}),signal:controller.signal});if(!controller.signal.aborted)setResult(answer)}
    catch(cause){if(!controller.signal.aborted)setError(cause.message)}finally{if(!controller.signal.aborted)setBusy(false)}
  }
  const selected=evidence?.stock.find(row=>row.id===site)
  return <div className="ap-block"><button type="button" className="secondary-button" aria-expanded={open} onClick={()=>{invalidate();setOpen(!open)}}>{tr("Product mix recommendation")}</button>
    {open&&<div className="ap-form"><h3>{tr("Capacity-aware product recommendation")}</h3><p className="ap-note">{tr("Available stock comes from ERP. Enter explicit modeled costs, contribution and labor assumptions. The recommendation is advisory.")}</p>
      {!evidence&&!error&&<p role="status">{tr("Reading authorized stock...")}</p>}
      {evidence&&<form onSubmit={calculate}><div className="ap-fields"><label>{tr("Warehouse")}<select value={site} required onChange={e=>{invalidate();setSite(e.target.value)}}><option value="">{tr("Choose warehouse")}</option>{evidence.stock.map(row=><option key={row.id} value={row.id} disabled={row.available==null}>{row.name}</option>)}</select></label>
        {Object.entries({maximum:'Maximum planned quantity',cost:'Modeled cost / unit (EGP)',contribution:'Modeled contribution / unit (EGP)',hours:'Labor hours / unit',availableHours:'Available labor hours',budget:'Optional budget (EGP)'}).map(([key,label])=><label key={key}>{label}<input name={key} type="number" step="any" min={key==='contribution'?undefined:0} required={key!=='budget'} value={input[key]} onChange={e=>{invalidate();setInput({...input,[key]:e.target.value})}}/></label>)}</div>
        {selected&&<p className="ap-notice">{tr("Available")+" "}{selected.available??tr("unknown")} {evidence.unit}{tr(". Revalidated when solving.")}</p>}
        <button className="primary-button" disabled={busy}>{busy?tr("Calculating..."):tr("Calculate product recommendation")}</button></form>}
      {error&&<p className="module-error" role="alert">{localError(error)}</p>}{result&&<div role="status" className="ap-notice"><b>{result.solver.status}</b> | {result.solver.message}{result.decisions?.length>0&&<p>{tr("Recommended quantity")+" "}{result.decisions[0].quantity} {result.decisions[0].unit}{" "+tr("| Modeled contribution EGP")+" "}{result.totalContribution}{" "+tr("| modeled cost EGP")+" "}{result.totalCost}</p>}</div>}
      <Link to={'/operations-research?'+new URLSearchParams({resource:'capacity',productId,warehouseId:site})} className="secondary-button">{tr("Review advanced capacity planning")}</Link>
    </div>}
  </div>
}
