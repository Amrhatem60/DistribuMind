import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { Link, useOutletContext } from 'react-router-dom'
import { apiRequest } from '../../services/api'
import { previousDays } from '../modules/forecastPresentation'
import './replenishment.css'


export function ReplenishmentPanel({ productId, warehouseId='', onApply, allowsDecimal=false }) {
  const {t:tr,number,unit:displayUnit,error:localError}=useI18n('operations')
  const value=(quantity,unit)=>quantity==null?tr('Unavailable'):`${number(quantity,{maximumFractionDigits:3})} ${displayUnit(unit)}`
  const roles=useOutletContext()?.roles || []
  const allowed=roles.some(role=>['MANAGER','PURCHASING','SUPER_ADMIN'].includes(role))
  const [open,setOpen]=useState(false)
  const [options,setOptions]=useState(null)
  const [site,setSite]=useState(warehouseId)
  const [cost,setCost]=useState({ordering:'',holding:'',lead:''})
  const [result,setResult]=useState(null)
  const [error,setError]=useState('')
  const [busy,setBusy]=useState(false)
  const [limits,setLimits]=useState({price:'',minimum:'',multiple:allowsDecimal?'0.001':'1',maximum:'',storage:'',budget:''})
  const [constrained,setConstrained]=useState(null)
  const request=useRef(null)
  useEffect(()=>{
    if(!open||!allowed||!productId)return
    const controller=new AbortController()
    apiRequest('/inventory/forecast/options',{signal:controller.signal}).then(data=>{
      if(!controller.signal.aborted)setOptions(data)
    }).catch(cause=>{if(!controller.signal.aborted)setError(cause.message)})
    return()=>{controller.abort();request.current?.abort()}
  },[open,allowed,productId])
  if(!allowed||!productId)return null
  function clear(){
    request.current?.abort();setResult(null);setConstrained(null);setBusy(false);setError('')
  }
  async function estimate(){
    clear()
    if(!site||!options?.warehouses.some(row=>row.id===site)||!options.products.some(row=>row.id===productId)) {
      setError('Choose an authorized warehouse and active product.');return
    }
    if(Boolean(cost.ordering)!==Boolean(cost.holding)||[cost.ordering,cost.holding].some(n=>n!==''&&(!Number.isFinite(Number(n))||Number(n)<=0))){
      setError('Enter both positive ordering and annual holding costs, or leave both blank.');return
    }
    if(cost.lead!==''&&(!Number.isInteger(Number(cost.lead))||Number(cost.lead)<1||Number(cost.lead)>90)){
      setError('Lead time must be a whole number from 1 to 90 days.');return
    }
    const controller=new AbortController();request.current=controller;setBusy(true)
    try{
      const to=options.latestHistoryDate
      const data=await apiRequest('/inventory/forecast',{method:'POST',signal:controller.signal,body:JSON.stringify({
        productId,warehouseId:site,from:previousDays(to,89),to,frequency:'DAILY',horizon:30,
        orderingCost:cost.ordering?Number(cost.ordering):null,holdingCost:cost.holding?Number(cost.holding):null,
        leadTimeDays:cost.lead?Number(cost.lead):null,
      })})
      if(!controller.signal.aborted)setResult(data)
    }catch(cause){if(!controller.signal.aborted)setError(cause.message)}
    finally{if(!controller.signal.aborted)setBusy(false)}
  }
  const unit=result?.product.unit
  const plan=result?.result.inventoryPlan
  const eligible=result?.result.status==='FORECAST'&&result?.result.confidence!=='LIMITED'
  const orderQuantity=result?.eoq?.orderQuantity
  const draftQuantity=orderQuantity>0?(allowsDecimal?Math.ceil(orderQuantity*1000)/1000:Math.ceil(orderQuantity)):null
  async function advancedEstimate(apply=false){
    if(!result||!options)return
    const numeric=key=>limits[key]===''?null:Number(limits[key])
    if(['price','minimum','multiple'].some(key=>numeric(key)==null||!Number.isFinite(numeric(key)))||
      numeric('multiple')<=0||(!allowsDecimal&&!Number.isInteger(numeric('multiple')))||
      Math.abs(numeric('multiple')*1000-Math.round(numeric('multiple')*1000))>1e-8){
      setError('Enter an explicit unit price, minimum, and a positive order multiple compatible with the product unit.');return
    }
    const previous=constrained
    request.current?.abort()
    const controller=new AbortController();request.current=controller;setBusy(true);setError('')
    try{
      const to=options.latestHistoryDate
      const next=await apiRequest('/optimization/procurement/forecast-eoq',{method:'POST',signal:controller.signal,
        body:JSON.stringify({forecast:{productId,warehouseId:site,from:previousDays(to,89),to,frequency:'DAILY',horizon:30,
          leadTimeDays:cost.lead?Number(cost.lead):null},
          constraints:{orderingCost:Number(cost.ordering),holdingCost:Number(cost.holding),minimum:numeric('minimum'),multiple:numeric('multiple'),
            maximum:numeric('maximum'),storageCapacity:numeric('storage'),orderBudget:numeric('budget'),discount:'ALL_UNITS',
            tiers:[{from:0,unitCost:numeric('price')}]}})})
      if(controller.signal.aborted)return
      setConstrained(next)
      if(apply){
        const amount=next.optimization?.recommended?.quantity
        if(next.optimization?.status==='OPTIMAL'&&amount===previous?.optimization?.recommended?.quantity&&
            next.forecast.inventory.available===previous.forecast.inventory.available&&
            next.forecast.result.total===previous.forecast.result.total&&Number.isFinite(amount)&&amount>0){
          onApply(String(amount))
        }else setError('The current forecast or recommendation changed. Review the refreshed result before applying.')
      }
    }catch(cause){if(!controller.signal.aborted)setError(cause.message)}
    finally{if(!controller.signal.aborted)setBusy(false)}
  }
  return <div className="decision-replenishment">
    <button type="button" className="secondary-button" aria-expanded={open} onClick={()=>{if(open)clear();setOpen(!open)}}>{tr("Replenishment advice")}</button>
    {open&&<div className="decision-replenishment-body">
      <p>{tr("Evaluate recorded demand and current stock for one site. Ordering and holding costs are explicit assumptions.")}</p>
      {!options&&!error&&<p role="status">{tr("Loading authorized choices…")}</p>}
      {options&&<div className="decision-context-fields">
        <label>{tr("Planning warehouse")}<select aria-label={tr("Planning warehouse")} value={site} onChange={event=>{clear();setSite(event.target.value)}}>
          <option value="">{tr("Choose warehouse")}</option>{options.warehouses.map(row=><option key={row.id} value={row.id}>{row.name}</option>)}
        </select></label>
        <label>{tr("Ordering cost (EGP/order)")}<input aria-label={tr("Ordering cost")} type="number" step="any" value={cost.ordering}
          onChange={event=>{clear();setCost({...cost,ordering:event.target.value})}}/></label>
        <label>{tr("Holding cost (EGP/unit/year)")}<input aria-label={tr("Holding cost")} type="number" step="any" value={cost.holding}
          onChange={event=>{clear();setCost({...cost,holding:event.target.value})}}/></label>
        <label>{tr("Supplier lead time (days)")}<input type="number" step="any" value={cost.lead}
          onChange={event=>{clear();setCost({...cost,lead:event.target.value})}} placeholder={tr("Unavailable")}/></label>
        <button className="primary-button" type="button" disabled={busy||!site} onClick={estimate}>{busy?tr("Evaluating…"):tr("Calculate advice")}</button>
      </div>}
      {error&&<p role="alert" className="module-error">{localError(error)}</p>}
      {result&&<>
        <p className="decision-evidence" role="status">{result.result.confidence==='LIMITED'?tr("Limited confidence — review evidence"):tr(result.result.status)} · {tr(result.result.selectedModel||'Model unavailable')}</p>
        <dl className="decision-context-metrics">{[
          ['Available inventory',result.inventory.available],['Expected issues',result.result.total],
          ['Outstanding demand',result.commitments.openDemand],['Authorized incoming',result.commitments.authorizedIncoming],
          ['Projected shortage',plan?.shortage],['Projected remaining',plan?.remainingAfterHorizon],
          ['Replenishment estimate',plan?.replenishment],['Economic order quantity',orderQuantity],
        ].map(([label,n])=><div key={label}><dt>{tr(label)}</dt><dd>{value(n,unit)}</dd></div>)}</dl>
        <p>{tr("Coverage:")+" "}{plan?.stockCoverageDays!=null?value(plan.stockCoverageDays,'days'):plan?.coverageAtLeastDays!=null?'At least '+plan.coverageAtLeastDays+' days':tr("Unavailable")}{tr(". Lead-time demand:")+" "}{value(plan?.leadTimeDemand,unit)}{tr(". Safety stock:")+" "}{value(plan?.safetyStock,unit)}{tr(". Stock and commitments are reported separately.")}</p>
        <p>{tr("EOQ balances annual ordering and holding costs. Current stock, coverage and commitments inform the purchase timing decision.")}</p>
        {onApply&&eligible&&draftQuantity!=null&&<button type="button" className="secondary-button"
          onClick={()=>onApply(String(draftQuantity))}>{tr("Apply EOQ to draft (")}{number(draftQuantity,{maximumFractionDigits:3})} {unit}{tr(", rounded up for order entry)")}</button>}
        {(!eligible||!result.eoq)&&<p>{tr("EOQ is unavailable unless the forecast qualifies and both cost assumptions are supplied.")}</p>}
        {onApply&&eligible&&result.eoq&&<details className="decision-constrained"><summary>{tr("Budget and order constraints")}</summary>
          <div className="decision-context-fields">{[['price','Purchase price (EGP/unit)'],['minimum','Minimum order'],['multiple','Order multiple'],
            ['maximum','Maximum order'],['storage','Lot storage capacity'],['budget','Budget per order (EGP)']].map(([key,label])=>
              <label key={key}>{tr(label)}<input aria-label={label} type="number" step="any" value={limits[key]}
                onChange={event=>{request.current?.abort();setBusy(false);setConstrained(null);setLimits({...limits,[key]:event.target.value})}}/></label>)}</div>
          <button type="button" className="secondary-button" disabled={busy} onClick={()=>advancedEstimate()}>{tr("Calculate constrained quantity")}</button>
          {constrained&&<p role="status">{tr(constrained.optimization?.status||'Forecast unavailable')}{" "+tr("· Constrained order")+" "}{value(constrained.optimization?.recommended?.quantity,unit)}</p>}
          {constrained?.optimization?.status==='OPTIMAL'&&<button type="button" disabled={busy} className="secondary-button"
            onClick={()=>advancedEstimate(true)}>{tr("Revalidate and apply constrained order")}</button>}
        </details>}
        {!onApply&&<div className="decision-context-links">
          <Link to={'/demand-planning?'+new URLSearchParams({productId,warehouseId:site,horizon:'30'})}>{tr("Open Forecasting")}</Link>
          {roles.some(role=>['MANAGER','SUPER_ADMIN'].includes(role))&&result.eoq&&<Link to="/operations-research?type=EOQ" state={{decision:{
            unit,annualDemand:result.eoq.annualizedDemand,orderingCost:cost.ordering,holdingCost:cost.holding,
            label:'Eligible Forecasting V2 result · '+result.product.name}}}>{tr("Review in Decision Intelligence")}</Link>}
        </div>}
        <details><summary>{tr("Evidence and limitations")}</summary><ul>{result.limitations.map(note=><li key={note}>{tr(note)}</li>)}</ul></details>
      </>}
    </div>}
  </div>
}
