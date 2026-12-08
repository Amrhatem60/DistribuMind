import { lazy, Suspense, useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ArrowRight, Boxes, Building2, ClipboardList, Package, RefreshCw, Truck, Users, AlertTriangle } from 'lucide-react'
import { apiRequest } from '../../services/api'
import { observeDashboardRequest } from './dashboardRequests'
import { ResponseSource } from '../../components/WorkspacePrimitives'
const AnalyticsCharts = lazy(() => import('./AnalyticsCharts'))

function localDate(date){return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`}
function Metric({label,value,Icon,tone}){return <div className="kpi-card"><div className="kpi-top"><span>{label}</span><div className={`kpi-icon ${tone}`}><Icon size={19}/></div></div><div className="kpi-value">{value??'—'}</div><div className="kpi-foot"><span>Current server data</span></div></div>}

export default function Dashboard(){
 const [period,setPeriod]=useState(()=>{const to=new Date(),from=new Date(to.getFullYear(),to.getMonth(),1);return {from:localDate(from),to:localDate(to)}})
 const [revision,setRevision]=useState(0)
 const navigate=useNavigate()
 const valid = period.from && period.to && period.from <= period.to &&
   (Date.parse(period.to) - Date.parse(period.from)) / 86400000 <= 366
 return <div className="page-enter">
  <div className="page-heading"><div><div className="eyebrow">LIVE OPERATIONAL OVERVIEW</div><h1>Business dashboard</h1><p>Review operational activity and issued sales.</p></div><div className="heading-actions"><button className="secondary-button" onClick={()=>setRevision(value=>value+1)} disabled={!valid}><RefreshCw size={16}/> Refresh</button><button className="primary-button" onClick={()=>navigate('/purchase-orders')}><ClipboardList size={16}/> Purchase orders <ArrowRight size={15}/></button></div></div>
  <div className="dashboard-period panel"><label>From<input type="date" value={period.from} onChange={event=>setPeriod(value=>({...value,from:event.target.value}))}/></label><label>To<input type="date" value={period.to} onChange={event=>setPeriod(value=>({...value,to:event.target.value}))}/></label><span>Period activity uses transaction dates. Current counts show the latest state.</span></div>
  {valid ? <DashboardReport key={`${period.from}/${period.to}/${revision}`} period={period} /> :
    <p className="workspace-error" role="alert">Select an ordered date range of up to 367 calendar days.</p>}
 </div>
}

function DashboardReport({period}){
 const query=new URLSearchParams(period).toString()
 const [overview,setOverview]=useState({status:'loading'})
 const [charts,setCharts]=useState({status:'loading'})
 const [summary,setSummary]=useState({status:'idle'})
 const cancelSummary=useRef(null)
 const navigate=useNavigate()
 useEffect(()=>{
  const stopOverview=observeDashboardRequest(signal=>apiRequest(`/analytics/dashboard?${query}`,{signal}),setOverview)
  const stopCharts=observeDashboardRequest(signal=>apiRequest(`/analytics/workspace?${query}`,{signal}),setCharts)
  return()=>{stopOverview();stopCharts();cancelSummary.current?.()}
 },[query])
 const data=overview.data
 const metrics=data?[
  {label:'Active products',value:data.activeProducts,Icon:Package,tone:'blue'},
  {label:'Active customers',value:data.activeCustomers,Icon:Users,tone:'green'},
  {label:'Open purchase orders',value:data.openPurchaseOrders,Icon:ClipboardList,tone:'orange'},
  {label:'Low stock items',value:data.lowStockItems,Icon:AlertTriangle,tone:'purple'},
 ]:[]
 function explainDashboard(){
  cancelSummary.current?.()
  cancelSummary.current=observeDashboardRequest(signal=>apiRequest(`/analytics/dashboard/summary?${query}`,{signal}),setSummary)
 }
 return <>
 {overview.status==='failed'&&<div className="dashboard-error" role="alert"><b>Dashboard data unavailable</b><span>{overview.error}</span></div>}
 <div className="kpi-grid">{overview.status==='loading'?Array.from({length:4},(_,index)=><div className="kpi-card metric-skeleton" key={index} aria-label="Loading dashboard metric"/>):metrics.map(metric=><Metric key={metric.label} {...metric}/>)}</div>
 {data&&<div className="dashboard-grid"><section className="panel dashboard-activity"><div className="panel-heading"><div><h3>Activity in selected period</h3><p>{data.from} to {data.to}</p></div></div><div className="activity-metrics"><div><span className="summary-dot blue-dot"/><div><small>Purchase orders created</small><b>{data.purchaseOrdersInPeriod}</b></div></div><div><span className="summary-dot green-dot"/><div><small>Goods receipts recorded</small><b>{data.goodsReceiptsInPeriod}</b></div></div><div><span className="summary-dot purple-dot"/><div><small>Issued invoices</small><b>{data.issuedInvoicesInPeriod}</b></div></div><div><span className="summary-dot blue-dot"/><div><small>Invoiced sales</small><b>{new Intl.NumberFormat(undefined,{style:'currency',currency:'EGP'}).format(data.invoicedSales)}</b></div></div><div><span className="summary-dot purple-dot"/><div><small>Delivered stops</small><b>{data.deliveredStopsInPeriod}</b></div></div><div><span className="summary-dot green-dot"/><div><small>On-time delivery</small><b>{data.onTimeDeliveryPercent == null ? '—' : `${data.onTimeDeliveryPercent}%`}</b></div></div></div><button className="text-button" onClick={()=>navigate('/goods-receipts')}>View goods receipts <ArrowRight size={15}/></button></section>
 <section className="panel dashboard-limitations"><div className="panel-heading"><div><h3>Data coverage</h3><p>Metrics are shown only when their source workflows exist.</p></div></div><div className="coverage-note"><Building2 size={18}/><p>On-time delivery compares completed stop dates with the planned date.</p></div><div className="coverage-note"><Boxes size={18}/><p>Demand planning uses ISSUE_OUT stock movements as a fulfillment proxy, not confirmed sales demand.</p></div><div className="coverage-note"><Truck size={18}/><p>{data.limitation}</p></div></section></div>}
 {data&&<button className="secondary-button" onClick={explainDashboard} disabled={summary.status==='loading'}>{summary.status==='loading'?'Preparing summary…':'Explain operational KPIs'}</button>}
 {summary.status==='ready'&&<section className="panel ai-explanation" aria-live="polite"><b>Operational KPI explanation</b> <ResponseSource source={summary.data.source}/><p>{summary.data.explanation||'No explanation was returned.'}</p></section>}
 {summary.status==='failed'&&<p className="workspace-error" role="alert">{summary.error}</p>}
 <Suspense fallback={<p role="status">Loading charts…</p>}><AnalyticsCharts report={charts.data} period={period} loading={charts.status==='loading'} failed={charts.status==='failed'}/></Suspense>
 {overview.status==='empty'&&<div className="panel empty-cell">No dashboard data is available.</div>}
 </>
}


