import {useI18n} from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { Link, useOutletContext } from 'react-router-dom'
import { ArrowUpRight, RefreshCw, Sparkles } from 'lucide-react'
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { canOpen } from '../../app/Shell'
import { apiRequest } from '../../services/api'
import { today, Trend, Table, useReportFormat } from '../intelligence/reportUi'
import '../intelligence/intelligence.css'
import { fillReportingDates, observeDashboardRequest } from './dashboardRequests'
import './managementDashboard.css'

const endpoint = '/analytics/management'
const allowed = ['MANAGER','SUPER_ADMIN','ADMIN','FINANCE','PURCHASING','SALES_REP','WAREHOUSE']
const parameters = values => new URLSearchParams(Object.entries(values).filter(([, value]) => value)).toString()

function destination(path, data, view) {
  if (path === '/analytics/intelligence') return path + '?' + parameters({
    from: data.from, to: data.to, warehouse: data.selectedSite?.id, view,
  })
  if (path === '/inventory/stock-health') return path + '?' + parameters({ attentionOnly:'true', warehouseId:data.selectedSite?.id })
  if (path === '/purchase-orders') return path + '?openOnly=true'
  return path
}

function Panel({ title, id, detail, children, action }) {
  const { t } = useReportFormat()
  return <section className="exec-panel" id={id}>
    <div className="exec-section-heading"><div><h2>{t(title)}</h2>{detail && <p>{t(detail)}</p>}</div>{action}</div>
    {children}
  </section>
}

function Drill({ to, children }) {
  const { t } = useReportFormat()
  return <Link className="exec-link" to={to}>{typeof children==='string'?t(children):children}<ArrowUpRight size={15} aria-hidden="true"/></Link>
}

function MetricGroup({ title, items }) {
  const { t } = useReportFormat()
  if (!items.length) return null
  return <section className="exec-metric-group"><h3>{t(title)}</h3><dl>
    {items.map(([label,value,detail]) => <div key={label}><dt>{t(label)}</dt><dd>{value}</dd>{detail && <dd>{t(detail)}</dd>}</div>)}
  </dl></section>
}

function Overview({ data }) {
  const {t:localizeUi}=useI18n('biSuite')
  const { t, money, pct, count, formatTime } = useReportFormat()
  const { sales, receivables, stock, delivery, procurement, openSalesOrders } = data
  const period = [
    ...(sales ? [['Net invoiced sales',money(sales.net),'Issued invoices less approved credits'],
      ['Comparable growth',pct(sales.growth),`vs ${sales.previousFrom} to ${sales.previousTo}`],
      ['Recorded gross contribution',money(sales.contribution),
        sales.missingCost ? `${count(sales.missingCost)} entries lack cost evidence` : `Margin ${pct(sales.margin)}`]] : []),
    ...(receivables?.allocated != null ? [['Allocated collections',money(receivables.allocated),'Selected receipts, allocated as of today']] : []),
    ...(procurement?.postedReceipts != null && !sales ? [['Posted goods receipts',count(procurement.postedReceipts), 'Received in selected period']] : []),
    ...(delivery && !sales ? [['Delivered stops',count(delivery.delivered),'By plan date in period']] : []),
  ]
  const current = [
    ...(receivables ? [['Outstanding receivables',money(receivables.outstanding), `${money(receivables.overdue)} overdue`]] : []),
    ...(stock?.knownValue != null ? [['Known stock value',money(stock.knownValue),
      stock.missingValue ? `Partial · ${count(stock.missingValue)} balances lack valuation` : 'Positive warehouse balances have cost evidence']] : []),
    ...(stock ? [['Stock positions to review',count((stock.health.OUT_OF_STOCK || 0) + (stock.health.LOW_STOCK || 0) +
      (stock.health.FULLY_RESERVED || 0)), 'Out of stock, low, or fully reserved']] : []),
    ...(openSalesOrders != null && !sales ? [['Open sales orders',count(openSalesOrders),'Confirmed or partially fulfilled']] : []),
    ...(procurement && !sales ? [['Open purchase orders',count(procurement.openOrders),'Submitted, approved or partially received']] : []),
  ]
  return <section className="exec-summary" aria-labelledby="exec-summary-title">
    <div className="exec-summary-title"><h2 id="exec-summary-title">{t('Executive overview')}</h2>
      <p>{data.selectedSite?.name || t('All authorized records')}{" "+localizeUi("· refreshed")+" "}{formatTime(data.generatedAt)}{" "+localizeUi("Cairo")}</p></div>
    <div className="exec-metric-groups">
      <MetricGroup title={`Activity · ${data.from} to ${data.to}`} items={period}/>
      <MetricGroup title={`Current position · ${data.asOf}`} items={current}/>
    </div>
  </section>
}

function Attention({ items, data, roles }) {
  const {t:localizeUi}=useI18n('biSuite')
  const { money, qty } = useReportFormat()
  return <ul className="exec-attention">{items.map(item => <li key={item.title}>
    <div className="exec-attention-meta"><span className={'exec-priority '+item.priority.toLowerCase()}>{localizeUi(item.priority)}</span>
      {item.value != null && <strong>{item.unit === 'EGP' ? money(item.value) : `${qty(item.value)} ${localizeUi(item.unit)}`}</strong>}</div>
    <h3>{localizeUi(item.title)}</h3><p>{localizeUi(item.reason)}</p><small>{localizeUi(item.basis)}</small>
    {canOpen(item.destination,roles) && <Drill to={destination(item.destination,data,item.destination==='/analytics/intelligence'?'receivables':undefined)}>{localizeUi("Open records")}</Drill>}
  </li>)}</ul>
}

function SalesAndReceivables({ data, roles }) {
  const {t:localizeUi}=useI18n('biSuite')
  const { money, qty } = useReportFormat()
  const { sales, receivables } = data
  if (!sales || !receivables) return null
  const buckets = ['Current','1–30','31–60','61–90','91+'].map(label => ({ label,value:receivables.aging[label] }))
  return <div className="exec-pair">
    <Panel title={localizeUi("Sales & contribution")} detail={`Net sales in the previous equal-length period · ${money(sales.previousNet)}`}
      action={<Drill to={destination('/analytics/intelligence',data)}>{localizeUi("Business intelligence")}</Drill>}>
      <div className="exec-chart" role="img" aria-label={localizeUi("Net invoiced sales and recorded gross contribution by day")}>
        <Trend rows={fillReportingDates(sales.trend,['net','contribution'],data.from,data.to)}
          series={[['net','Net sales'],['contribution','Gross contribution']]}/>
      </div>
      <Table columns={['Leading invoiced products','Invoiced lines','Contribution']} rows={sales.products.map(({name,invoiced,contribution}, index) =>
        [index,name,money(invoiced),money(contribution)])}/>
      {sales.unattributedProducts && <p className="exec-note">{localizeUi("Some credits or invoice balances lack product attribution. Product contribution appears only when supported.")}</p>}
      {!!sales.customers.length && <details><summary>{localizeUi("Customer contribution")}</summary>
        <Table columns={['Customer','Recorded contribution']} rows={sales.customers.map(({name,contribution},index) => [index,name,money(contribution)])}/>
      </details>}
      <div className="exec-links">
        <Drill to={destination('/analytics/intelligence',data,'profitability')}>{localizeUi("BI profitability")}</Drill>
        {canOpen('/profitability',roles) && <Drill to="/profitability">{localizeUi("Invoice-line cost coverage")}</Drill>}
        {canOpen('/invoices',roles) && <Drill to="/invoices">{localizeUi("Invoices")}</Drill>}
      </div>
    </Panel>
    <Panel title={localizeUi("Receivables & collections")} detail={`Current aging as of ${data.asOf} · Cairo`}
      action={<Drill to={destination('/analytics/intelligence',data,'receivables')}>{localizeUi("Financial intelligence")}</Drill>}>
      {receivables.outstanding > 0 ? <div className="exec-aging" role="img" aria-label={localizeUi("Outstanding receivables by aging bucket")}>
        <ResponsiveContainer width="100%" height="100%" minWidth={0}>
          <BarChart data={buckets} margin={{top:10,right:12,bottom:0,left:8}}>
            <CartesianGrid vertical={false} stroke="#e2e8f1"/><XAxis dataKey="label" tick={{fontSize:11}}/>
            <YAxis width={64} tickFormatter={qty}/><Tooltip formatter={money}/><Bar name="Outstanding" dataKey="value" fill="#315D87" isAnimationActive={false}/>
          </BarChart>
        </ResponsiveContainer>
      </div> : <p className="exec-empty">{localizeUi("No outstanding receivables in this scope.")}</p>}
      <div className="exec-aging-values">{buckets.map(bucket => <div key={bucket.label}><small>{bucket.label}</small><b>{money(bucket.value)}</b></div>)}</div>
      {receivables.received == null ? <p className="exec-note">{localizeUi("Receipt cohorts are available at company scope. Unapplied receipts cannot be assigned to a warehouse.")}</p>
        : <MetricGroup title={localizeUi("Payments recorded during the period")} items={[
          ['Recorded',money(receivables.received)],['Currently allocated',money(receivables.allocated)],
          ['Currently unapplied',money(receivables.unapplied)],
        ]}/>}
      {canOpen('/payments',roles) && <Drill to="/payments">{localizeUi("Payments")}</Drill>}
    </Panel>
  </div>
}

function Operations({ data, roles }) {
  const {t:localizeUi}=useI18n('biSuite')
  const { count, status } = useReportFormat()
  const { stock, procurement, delivery, openSalesOrders, salesCommitments } = data
  return <div className="exec-pair">
    {stock && <Panel title={localizeUi("Inventory position")} detail="Current monitored balances by unit"
      action={<Drill to={destination('/inventory/stock-health',data)}>{localizeUi("Stock health")}</Drill>}>
      <Table columns={['Unit','Physical','Reserved','Available']} rows={stock.quantities.map(row =>
        [row.unit,row.unit,count(row.physical),count(row.reserved),count(row.available)])}/>
      <p className="exec-note">{localizeUi("Availability is physical stock less reservations. Stock held or in transit is separate from sellable availability.")}</p>
      <Table columns={['Product and warehouse','Available','Status']} rows={stock.alerts.map((alert,index) => [index,
        <>{alert.sku} · {alert.product}<small className="exec-cell-note">{alert.warehouse}</small></>,
        `${count(alert.available)} ${alert.unit}`,status(alert.status)])} empty="No monitored stock exceptions in this scope."/>
      {!!stock.transit?.length && <details><summary>{localizeUi("Dispatched stock in custody")}</summary>
        <Table columns={['Unit','In transit','Held within transit']} rows={stock.transit.map(row =>
          [row.unit,row.unit,count(row.quantity),count(row.heldWithinTransit)])}/>
        <p className="exec-note">{localizeUi("Held quantities are part of transit custody. Transfers involving this site can also appear in another site's view.")}</p>
      </details>}
      {stock.unvaluedTransit > 0 && <p className="exec-note">{count(stock.unvaluedTransit)}{" "+localizeUi("legacy transfers lack line custody valuation.")}</p>}
    </Panel>}
    <Panel title={localizeUi("Commitments & delivery")} detail="Open positions are current. Completed activity uses the selected period.">
      <div className="exec-operating-lines">
        {openSalesOrders != null && <div><span>{localizeUi("Open sales orders")}</span><strong>{count(openSalesOrders)}</strong>
          <Drill to="/sales-orders">{localizeUi("Sales orders")}</Drill></div>}
        {procurement && <div><span>{localizeUi("Open purchase orders")}</span><strong>{count(procurement.openOrders)}</strong>
          <Drill to={destination('/purchase-orders',data)}>{localizeUi("Purchase orders")}</Drill></div>}
        {procurement?.postedReceipts != null && <div><span>{localizeUi("Posted receipts in period")}</span><strong>{count(procurement.postedReceipts)}</strong>
          {canOpen('/goods-receipts',roles) && <Drill to="/goods-receipts">{localizeUi("Goods receipts")}</Drill>}</div>}
        {delivery && <>
          <div><span>{localizeUi("Pending delivery stops")}</span><strong>{count(delivery.pending)}</strong><Drill to="/deliveries">{localizeUi("Delivery plans")}</Drill></div>
          <div><span>{localizeUi("Plans in period")}</span><strong>{count(delivery.plans)}</strong></div>
          <div><span>{localizeUi("Delivered stops in period")}</span><strong>{count(delivery.delivered)}</strong></div>
          <div><span>{localizeUi("Failed stops in period")}</span><strong>{count(delivery.failed)}</strong></div>
        </>}
      </div>
      {salesCommitments && <>
        <h3>{localizeUi("Sales fulfilment commitments")}</h3>
        <Table columns={['Unit','Ordered','Issued','Outstanding']} rows={salesCommitments.map(row =>
          [row.unit,row.unit,count(row.ordered),count(row.fulfilled),count(row.remaining)])}
          empty="No open sales commitments in this scope."/>
        <p className="exec-note">{localizeUi("Quantities are for confirmed and partially fulfilled orders. Stock issues record fulfilment; delivery stops are tracked separately.")}</p>
      </>}
      {procurement?.authority && <>
        <h3>{localizeUi("Authorized incoming stock")}</h3>
        <Table columns={['Unit','Authorized','Posted physical','Remaining']} rows={procurement.authority.map(row =>
          [row.unit,row.unit,count(row.authorized),count(row.physicallyReceived),count(row.remaining)])}
          empty="No active receiving allocations in this scope."/>
        <p className="exec-note">{localizeUi("Remaining approved authority is capacity to receive. Confirmed posted receipts are shown separately.")}</p>
      </>}
    </Panel>
  </div>
}

function ForecastPanel({ data, roles }) {
  const {t:localizeUi}=useI18n('biSuite')
  const { count, status, formatTime } = useReportFormat()
  const [options, setOptions] = useState({ status:'idle' })
  const [site,setSite] = useState(data.selectedSite?.id || '')
  const [products,setProducts] = useState([])
  const [forecast,setForecast] = useState({ status:'idle' })
  const request = useRef(null)
  useEffect(() => () => request.current?.(),[])
  function discover() {
    request.current?.()
    request.current = observeDashboardRequest(signal => apiRequest('/inventory/forecast/options',{signal}),setOptions)
  }
  function clearForecast() {
    request.current?.()
    setForecast({status:'idle'})
  }
  function refresh(event) {
    event.preventDefault()
    request.current?.()
    request.current = observeDashboardRequest(signal => apiRequest(endpoint+'/forecast',{
      method:'POST', body:JSON.stringify({warehouseId:site,productIds:products}), signal,
    }),setForecast)
  }
  const rows = forecast.data?.rows || []
  const choices = (options.data?.warehouses || []).filter(warehouse => !data.selectedSite || warehouse.id === data.selectedSite.id)
  return <Panel id="prediction" title={localizeUi("Demand outlook")} detail="On-demand forecasts for recorded fulfilment issues · 90 days of history, 30 days ahead"
    action={<Drill to="/demand-planning">{localizeUi("Demand Forecasting")}</Drill>}>
    {options.status === 'idle' && <button className="secondary-button" onClick={discover}>{localizeUi("Choose forecast products")}</button>}
    {options.status === 'loading' && <p role="status">{localizeUi("Loading authorized forecast choices…")}</p>}
    {options.status === 'failed' && <p role="alert">{options.error} <button className="text-button" onClick={discover}>{localizeUi("Retry")}</button></p>}
    {options.data && !choices.length && <p role="status">{localizeUi("No authorized forecast warehouses match this selection.")}</p>}
    {!!choices.length && <form className="exec-filters exec-forecast-filters" onSubmit={refresh}>
      <label>{localizeUi("Forecast warehouse")}<select value={site} required onChange={event => { clearForecast();setSite(event.target.value) }}>
        <option value="">{localizeUi("Choose warehouse")}</option>
        {choices.map(row => <option key={row.id} value={row.id}>{row.name}</option>)}
      </select></label>
      {[0,1,2].map(index => (index === 0 || products[index-1]) && <label key={index}>{localizeUi("Product")+" "}{index+1}
        <select value={products[index] || ''} required={index===0} onChange={event => {
          clearForecast()
          setProducts([...products.slice(0,index),event.target.value,...(event.target.value?products.slice(index+1):[])].filter(Boolean))
        }}><option value="">{index===0?localizeUi("Choose product"):localizeUi("Optional")}</option>
          {options.data.products.filter(row => !products.includes(row.id) || products[index] === row.id).map(row =>
            <option key={row.id} value={row.id}>{row.sku} · {row.name}</option>)}
        </select></label>)}
      <button className="primary-button" disabled={forecast.status==='loading' || !site || !products.length}>{localizeUi("Refresh outlook")}</button>
    </form>}
    {forecast.status === 'loading' && <p role="status">{localizeUi("Evaluating selected product histories…")}</p>}
    {forecast.status === 'failed' && <p role="alert">{forecast.error}</p>}
    {forecast.data && <>
      <p className="exec-note" role="status">{forecast.data.evaluated}{" "+localizeUi("of")+" "}{forecast.data.requested}{" "+localizeUi("selected products returned estimates ·")+" "}{' '}{forecast.data.forecastFrom}{" "+localizeUi("to")+" "}{forecast.data.forecastTo} · {formatTime(forecast.data.generatedAt)}{" "+localizeUi("Cairo")}</p>
      <Table columns={['Product','Forecast status','Expected issues','Available','Coverage','Shortage','Replenishment','Remaining']} rows={rows.map(row =>
        [row.productId,<Drill to={'/demand-planning?'+parameters({ productId:row.productId, warehouseId:forecast.data.warehouse.id,horizon:30 })}>{row.product}</Drill>,
          <>{status(row.status)}<small className="exec-cell-note">{row.model || ''} {row.confidence ? '· '+status(row.confidence) : ''}</small></>,
          row.demand == null ? 'Unavailable' : `${count(row.demand)} ${row.unit}`,
          row.available == null ? 'Unavailable' : `${count(row.available)} ${row.unit}`,
          row.coverage != null ? `${count(row.coverage)} days` : row.coverageAtLeast != null ? `At least ${count(row.coverageAtLeast)} days` : 'Unavailable',
          row.shortage == null ? 'Unavailable' : `${count(row.shortage)} ${row.unit}`,
          row.replenishment == null ? 'Unavailable' : `${count(row.replenishment)} ${row.unit}`,
          row.remaining == null ? 'Unavailable' : `${count(row.remaining)} ${row.unit}`])}/>
      {rows.map(row => <details key={row.productId}><summary>{row.product}{" "+localizeUi("· evidence limits")}</summary>
        <ul>{row.limitations.map((item,index) => <li key={index}>{item}</li>)}</ul>
      </details>)}
      {!!forecast.data.attention.length && <Attention items={forecast.data.attention} {...{data,roles}}/>}
    </>}
  </Panel>
}

function Report({ data, roles }) {
  const {t:localizeUi}=useI18n('biSuite')
  const { money, count, status, formatDate } = useReportFormat()
  return <>
    <Overview data={data}/>
    <Panel id="attention" title={localizeUi("Management attention")} detail="Ranked from current ERP conditions">
      {data.attention.length ? <Attention items={data.attention} {...{data,roles}}/>
        : <p className="exec-empty">{localizeUi("No management alerts match the current rules and scope.")}</p>}
    </Panel>
    <SalesAndReceivables {...{data,roles}}/>
    <Operations {...{data,roles}}/>
    {data.forecast && <ForecastPanel {...{data,roles}}/>}
    {(data.scenarios || data.assistantQuestion) && <div className="exec-pair">
      {data.scenarios && <Panel title={localizeUi("Recent scenarios")} detail="Your saved hypothetical results" action={<Drill to="/what-if">{localizeUi("What-if scenarios")}</Drill>}>
        {data.scenarios.length ? data.scenarios.map(row => <div key={row.calculatedAt} className="exec-scenario">
          <h3>{row.name}</h3><p>{status(row.model)} · {formatDate(row.calculatedAt)}{" "+localizeUi("Cairo")}</p>
          {row.measure && <p>{row.measure} · <strong>{row.unit === 'EGP' ? money(row.alternative) : count(row.alternative)+' '+(row.unit || '')}</strong></p>}
        </div>) : <p className="exec-empty">{localizeUi("You have no saved scenario results.")}</p>}
      </Panel>}
      {data.assistantQuestion && <Panel title={localizeUi("Ask the Assistant")}>
        <Link className="exec-link" to="/assistant" state={{ question:data.assistantQuestion }}><Sparkles size={17} aria-hidden="true"/>
          {data.assistantQuestion}<ArrowUpRight size={15} aria-hidden="true"/></Link>
        {roles.includes('MANAGER')&&<div className="exec-links">
          <Drill to="/operations-research?type=WAREHOUSE">{localizeUi("Decision Intelligence · inventory allocation")}</Drill>
          <Drill to="/operations-research?type=EOQ">{localizeUi("Purchasing optimization")}</Drill>
          <Drill to="/operations-research?procurement=supplier">{localizeUi("Advanced procurement planning")}</Drill>
          <Drill to="/operations-research?resource=capacity">{localizeUi("Capacity planning")}</Drill>
          <Drill to="/operations-research?risk=stress">{localizeUi("Stock and purchasing risk")}</Drill>
        </div>}
      </Panel>}
    </div>}
  </>
}

export default function Dashboard() {
  const {t:localizeUi}=useI18n('biSuite')
  const {t}=useReportFormat()
  const user = useOutletContext()
  const roles = user?.roles || []
  const hasDashboard = roles.some(role => allowed.includes(role))
  const [form,setForm] = useState(() => {
    const to = today()
    return {from:to.slice(0,8)+'01',to,warehouseId:''}
  })
  const [applied,setApplied] = useState(form)
  const [revision,setRevision] = useState(0)
  const [warehouses,setWarehouses] = useState([])
  const [report,setReport] = useState({ status:'loading' })
  const valid = form.from && form.to && form.from <= form.to && (Date.parse(form.to)-Date.parse(form.from))/86400000 <= 366
  const query = parameters(applied)
  const request = `${query}/${revision}/${[...roles].sort().join(',')}`
  useEffect(() => {
    if (!hasDashboard) return
    return observeDashboardRequest(signal => apiRequest(`${endpoint}?${query}`,{signal}),next => {
      if (next.data) setWarehouses(next.data.sites)
      setReport({ ...next, request })
    })
  },[hasDashboard,query,request])
  const current = report.request === request ? report : {status:'loading'}
  if (!hasDashboard) return <p role="alert">{localizeUi("Your role does not grant access to this dashboard.")}</p>
  return <main className="exec-dashboard" aria-labelledby="dashboard-title">
    <header className="exec-header"><div><h1 id="dashboard-title">{t('Management dashboard')}</h1>
      <p>{localizeUi("Performance, operating commitments and decisions that need attention.")}</p></div>
      <button type="button" className="secondary-button" disabled={current.status==='loading'}
        onClick={() => setRevision(value=>value+1)}><RefreshCw size={16} aria-hidden="true"/>{" "+localizeUi("Refresh")}</button>
    </header>
    <form className="exec-filters" onSubmit={event => { event.preventDefault();if(valid) setApplied({...form}) }}>
      <label>{localizeUi("Period from")}<input type="date" name="from" required value={form.from} max={form.to}
        onChange={event=>setForm({...form,from:event.target.value})}/></label>
      <label>{localizeUi("Through")}<input type="date" name="to" required value={form.to} min={form.from}
        onChange={event=>setForm({...form,to:event.target.value})}/></label>
      <label>{localizeUi("Warehouse scope")}<select name="warehouseId" value={form.warehouseId}
        onChange={event=>setForm({...form,warehouseId:event.target.value})}>
        <option value="">{localizeUi("All authorized")}</option>{warehouses.map(site => <option key={site.id} value={site.id}>{site.name}</option>)}
      </select></label>
      <button className="primary-button" disabled={!valid}>{localizeUi("Apply filters")}</button>
    </form>
    {!valid && <p role="alert">{localizeUi("Choose an ordered period of up to 367 days.")}</p>}
    {current.status==='loading'&&<p className="exec-panel" role="status">{localizeUi("Loading authorized dashboard metrics…")}</p>}
    {current.status==='failed'&&<p className="exec-panel" role="alert">{current.error}</p>}
    {current.status==='empty'&&<p className="exec-panel" role="status">{localizeUi("No dashboard data is available.")}</p>}
    {current.data&&<Report key={request} data={current.data} roles={roles}/>}
  </main>
}
