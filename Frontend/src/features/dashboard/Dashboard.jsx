import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ArrowRight, Boxes, Building2, ClipboardList, Package, RefreshCw, Truck, Users, AlertTriangle } from 'lucide-react'
import { apiRequest } from '../../services/api'

function localDate(date){return `${date.getFullYear()}-${String(date.getMonth()+1).padStart(2,'0')}-${String(date.getDate()).padStart(2,'0')}`}
function Metric({label,value,Icon,tone}){return <div className="kpi-card"><div className="kpi-top"><span>{label}</span><div className={`kpi-icon ${tone}`}><Icon size={19}/></div></div><div className="kpi-value">{value??'—'}</div><div className="kpi-foot"><span>Current server data</span></div></div>}

export default function Dashboard(){
 const [period,setPeriod]=useState(()=>{const to=new Date(),from=new Date(to.getFullYear(),to.getMonth(),1);return {from:localDate(from),to:localDate(to)}})
 const [data,setData]=useState(null),[loading,setLoading]=useState(true),[error,setError]=useState(''),[refreshKey,setRefreshKey]=useState(0),[summary,setSummary]=useState(''),[summaryLoading,setSummaryLoading]=useState(false)
 const navigate=useNavigate()
 useEffect(()=>{let active=true;setLoading(true);setError('');apiRequest(`/analytics/dashboard?from=${period.from}&to=${period.to}`).then(value=>{if(active)setData(value)}).catch(cause=>{if(active)setError(cause instanceof Error?cause.message:'Unable to load dashboard data.')}).finally(()=>{if(active)setLoading(false)});return()=>{active=false}},[period.from,period.to,refreshKey])
 const metrics=data?[
  {label:'Active products',value:data.activeProducts,Icon:Package,tone:'blue'},
  {label:'Active customers',value:data.activeCustomers,Icon:Users,tone:'green'},
  {label:'Open purchase orders',value:data.openPurchaseOrders,Icon:ClipboardList,tone:'orange'},
  {label:'Low stock items',value:data.lowStockItems,Icon:AlertTriangle,tone:'purple'},
 ]:[]
 async function explainDashboard(){setSummaryLoading(true);setSummary('');try{const result=await apiRequest(`/analytics/dashboard/summary?from=${period.from}&to=${period.to}`);setSummary(result.explanation||'No explanation was returned.')}catch(cause){setError(cause instanceof Error?cause.message:'Dashboard summary is temporarily unavailable.')}finally{setSummaryLoading(false)}}
 return <div className="page-enter"><div className="page-heading"><div><div className="eyebrow">LIVE OPERATIONAL OVERVIEW</div><h1>Business dashboard</h1><p>Review operational activity and issued sales.</p></div><div className="heading-actions"><button className="secondary-button" onClick={explainDashboard} disabled={summaryLoading||loading||!data}>{summaryLoading?'Preparing summary…':'Explain operational KPIs'}</button><button className="secondary-button" onClick={()=>setRefreshKey(value=>value+1)} disabled={loading}><RefreshCw size={16}/> Refresh</button><button className="primary-button" onClick={()=>navigate('/purchase-orders')}><ClipboardList size={16}/> Purchase orders <ArrowRight size={15}/></button></div></div>
 <div className="dashboard-period panel"><label>From<input type="date" value={period.from} onChange={event=>setPeriod(value=>({...value,from:event.target.value}))}/></label><label>To<input type="date" value={period.to} onChange={event=>setPeriod(value=>({...value,to:event.target.value}))}/></label><span>Period activity uses order and receipt dates. Current counts show the latest state.</span></div>
 {error&&<div className="dashboard-error" role="alert"><b>Dashboard data unavailable</b><span>{error}</span></div>}
 <div className="kpi-grid">{loading&&!data?Array.from({length:4},(_,index)=><div className="kpi-card metric-skeleton" key={index} aria-label="Loading dashboard metric"/>):metrics.map(metric=><Metric key={metric.label} {...metric}/>)}</div>
 {data&&<div className="dashboard-grid"><section className="panel dashboard-activity"><div className="panel-heading"><div><h3>Activity in selected period</h3><p>{data.from} to {data.to}</p></div></div><div className="activity-metrics"><div><span className="summary-dot blue-dot"/><div><small>Purchase orders created</small><b>{data.purchaseOrdersInPeriod}</b></div></div><div><span className="summary-dot green-dot"/><div><small>Goods receipts recorded</small><b>{data.goodsReceiptsInPeriod}</b></div></div><div><span className="summary-dot purple-dot"/><div><small>Issued invoices</small><b>{data.issuedInvoicesInPeriod}</b></div></div><div><span className="summary-dot blue-dot"/><div><small>Invoiced sales</small><b>{new Intl.NumberFormat(undefined,{style:'currency',currency:'EGP'}).format(data.invoicedSales)}</b></div></div><div><span className="summary-dot purple-dot"/><div><small>Delivered stops</small><b>{data.deliveredStopsInPeriod}</b></div></div><div><span className="summary-dot green-dot"/><div><small>On-time delivery</small><b>{data.onTimeDeliveryPercent == null ? '—' : `${data.onTimeDeliveryPercent}%`}</b></div></div></div><button className="text-button" onClick={()=>navigate('/goods-receipts')}>View goods receipts <ArrowRight size={15}/></button></section>
 <section className="panel dashboard-limitations"><div className="panel-heading"><div><h3>Data coverage</h3><p>Metrics are shown only when their source workflows exist.</p></div></div><div className="coverage-note"><Building2 size={18}/><p>On-time delivery compares completed stop dates with the planned date.</p></div><div className="coverage-note"><Boxes size={18}/><p>Demand planning uses ISSUE_OUT stock movements as a fulfillment proxy, not confirmed sales demand.</p></div><div className="coverage-note"><Truck size={18}/><p>{data.limitation}</p></div></section></div>}
 {summary&&<section className="panel ai-explanation" aria-live="polite"><b>AI-generated explanation of operational KPIs</b><p>{summary}</p></section>}
 {!loading&&!data&&!error&&<div className="panel empty-cell">No dashboard data is available.</div>}
 </div>
}


