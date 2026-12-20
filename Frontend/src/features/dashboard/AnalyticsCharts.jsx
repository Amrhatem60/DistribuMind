import {useI18n} from '../../i18n/LocaleProvider'
import { BarChart3, CircleDollarSign, Layers3, PackageSearch } from 'lucide-react'
import { Area, AreaChart, Bar, BarChart, CartesianGrid, Cell, Legend, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { fillReportingDates } from './dashboardRequests'

const colors = ['#2860d8','#0d8b83','#7258bd','#a25c16','#4592bd','#b34e68']
const number = new Intl.NumberFormat('en-EG',{numberingSystem:'latn'})
export const currency = new Intl.NumberFormat('en-EG', { style:'currency', currency:'EGP', maximumFractionDigits:2 })
const compact = new Intl.NumberFormat('en-EG', { notation:'compact' })
const tick = { fill:'#52647b', fontSize:11 }

export function ChartCard({ title, description, rows, empty, loading, failed, children, wide }) {
  const {t,number:localNumber}=useI18n('analytics')
  const columns = Object.keys(rows?.[0] ?? {}).filter(key => key !== 'id')
  return <section className={`panel chart-card${wide ? ' chart-wide' : ''}`} aria-label={t(title)}>
    <header><h2>{t(title)}</h2><p>{t(description)}</p></header>
    {loading ? <div className="chart-skeleton" role="status">{t('Loading…')}</div>
      : failed || !rows?.length ? <div className="workspace-empty"><BarChart3 size={25}/><strong>{t(failed ? 'Data unavailable' : 'No activity to display')}</strong><span>{t(failed ? 'Refresh the dashboard to try again.' : empty)}</span></div>
      : <div className="chart-body">{children}<details className="chart-data"><summary>{t('View chart data')}</summary><div className="table-scroll"><table className="data-table"><thead><tr>{columns.map(key => <th key={key} scope="col">{t(key)}</th>)}</tr></thead><tbody>{rows.map((row, index) => <tr key={row.id || row.date || row.label || index}>{columns.map(key => <td key={key}>{typeof row[key]==='number'?localNumber(row[key]):row[key]??'—'}</td>)}</tr>)}</tbody></table></div></details></div>}
  </section>
}

function Trend({ data, series, money = false, area = false, stacked = false }) {
  const Chart = area ? AreaChart : BarChart
  const Series = area ? Area : Bar
  return <ResponsiveContainer width="100%" height={225}><Chart data={data} margin={{ top:12,right:14,bottom:4,left:0 }}>
    <CartesianGrid vertical={false} stroke="#e3eaf4" strokeDasharray="4 4"/><XAxis dataKey="date" tick={tick} tickFormatter={date => date.slice(5)} minTickGap={22} tickLine={false}/>
    <YAxis tick={tick} tickFormatter={value => compact.format(value)} allowDecimals={money} axisLine={false} tickLine={false}/>
    <Tooltip formatter={value => money ? currency.format(value) : number.format(value)}/>{series.length > 1 && <Legend/>}
    {series.map(([key,label], index) => <Series key={key} name={label} dataKey={key} stackId={stacked?'activity':undefined} stroke={colors[index]} fill={colors[index]} fillOpacity={area ? .15 : .9} strokeWidth={2} radius={area ? undefined : [5,5,0,0]} isAnimationActive={false}/>)}
  </Chart></ResponsiveContainer>
}

function Breakdown({ data }) {
  return <ResponsiveContainer width="100%" height={225}><PieChart><Pie data={data} nameKey="label" dataKey="value" innerRadius={47} outerRadius={73} paddingAngle={3} isAnimationActive={false}>
    {data.map((row,index) => <Cell key={row.label} fill={colors[index % colors.length]}/>)}</Pie><Tooltip/><Legend formatter={value => String(value).replaceAll('_',' ').toLowerCase()}/></PieChart></ResponsiveContainer>
}

function Ranking({ data, money }) {
  const max = Math.max(...data.map(row => row.value), 1)
  return <ol className="chart-ranking">{data.map(row => <li key={row.id ?? row.label}>
    <span>{row.label}</span><strong>{money ? currency.format(row.value) : number.format(row.value)}</strong>
    <div aria-hidden="true"><i style={{ width:`${Math.max(0,row.value)/max*100}%` }}/></div>
  </li>)}</ol>
}

export function DemandComparison({ rows }) {
  const {t}=useI18n('analytics')
  const data=rows.slice().sort((a,b)=>Number(b.totalDemand)-Number(a.totalDemand)).slice(0,8)
    .map(row=>({label:`${row.productName} · ${row.warehouseName}`,issues:row.totalDemand,invoiced:row.actualInvoicedUnits}))
  return <ChartCard title={t("Demand signals")} description="Highest issue-out rows for the selected period. Invoiced units are shown separately."
    rows={data} empty="Posted issues or invoices in the selected period appear here.">
    <ResponsiveContainer width="100%" height={235}><BarChart data={data} margin={{top:8,right:12,bottom:8,left:4}}>
      <CartesianGrid strokeDasharray="4 4" vertical={false}/><XAxis dataKey="label" hide/><YAxis tick={tick}/>
      <Tooltip/><Legend/><Bar dataKey="issues" name={t('Issue-out units')} fill={colors[0]} isAnimationActive={false}/>
      <Bar dataKey="invoiced" name={t('Invoiced units')} fill={colors[1]} isAnimationActive={false}/>
    </BarChart></ResponsiveContainer>
  </ChartCard>
}

export default function AnalyticsCharts({ report, period, loading, failed }) {
  const {t:localizeUi}=useI18n('biSuite')
  const cards = { loading, failed }
  const withDates = (rows, keys) => fillReportingDates(rows, keys, period.from, period.to)
  const trend = (keys, activityKeys = keys) => withDates(report?.trend.filter(row =>
    activityKeys.some(key => Number(row[key]) !== 0)), keys)
  const revenue = trend(['revenue'],['invoices'])
  const supply = trend(['orders','receipts'])
  const collections = trend(['payments'])
  const delivery = trend(['stops'])
  const outcomes = report?.detailed?.deliveryOutcomes
  const outcomeCount = outcomes?.reduce((sum,row)=>sum+Number(row.value),0) ?? 0
  const completedStops = outcomes?.find(row=>row.label==='DELIVERED')?.value ?? 0
  const completion = outcomeCount ? new Intl.NumberFormat('en-EG',{style:'percent',maximumFractionDigits:1}).format(completedStops/outcomeCount) : null
  return <>
    {report && <div className="analytics-current">
      <div className="kpi-card"><CircleDollarSign size={20}/><span>{localizeUi("Outstanding receivables")}</span><strong>{currency.format(report.current.receivables)}</strong><small>{localizeUi("Current issued invoice balance")}</small></div>
      <div className="kpi-card"><Layers3 size={20}/><span>{localizeUi("Pending sales orders")}</span><strong>{number.format(report.current.pendingSales)}</strong><small>{localizeUi("Draft, confirmed or partially fulfilled")}</small></div>
      <div className="kpi-card"><PackageSearch size={20}/><span>{report.current.unvaluedBalances ? 'Known stock value subtotal' : 'Stock carrying value'}</span><strong>{(report.current.inventoryValue ?? report.current.inventoryKnownValueSubtotal) == null ? localizeUi("Unavailable") : currency.format(report.current.inventoryValue ?? report.current.inventoryKnownValueSubtotal)}</strong><small>{report.current.unvaluedBalances ? `${report.current.unvaluedBalances} balances with incomplete valuation` : 'Current warehouse carrying value'}</small></div>
      <div className="kpi-card"><PackageSearch size={20}/><span>{localizeUi("In-transit carrying value")}</span>
        <strong>{currency.format(report.current.inTransitKnownValueSubtotal ?? 0)}</strong>
        <small>{report.current.unvaluedTransitTransfers
          ? 'Known subtotal. Some legacy transfers lack supported value.'
          : report.current.companyInventoryValue == null ? 'Company value incomplete'
            : 'Company inventory value ' + currency.format(report.current.companyInventoryValue)}</small></div>
    </div>}
    <div className="analytics-grid">
      <ChartCard {...cards} wide title={localizeUi("Invoiced revenue")} description="Issued invoice value by issue date, before return credits" rows={revenue} empty="Issued invoices in the selected period appear here."><Trend data={revenue} series={[[ 'revenue','Invoiced revenue' ]]} money area/></ChartCard>
      <ChartCard {...cards} title={localizeUi("Sales order mix")} description="Order status for the selected order dates" rows={report?.salesStatuses} empty="Sales orders in the selected period appear here."><Breakdown data={report?.salesStatuses}/></ChartCard>
      <ChartCard {...cards} title={localizeUi("Purchasing activity")} description="Purchase orders created and receipts posted" rows={supply} empty="Create a purchase order or post a receipt to populate this chart."><Trend data={supply} series={[[ 'orders','Purchase orders' ],[ 'receipts','Posted receipts' ]]}/></ChartCard>
      <ChartCard {...cards} title={localizeUi("Purchase order mix")} description="Status of orders placed during the selected period" rows={report?.purchaseStatuses} empty="Purchase orders in the selected period appear here."><Breakdown data={report?.purchaseStatuses}/></ChartCard>
      <ChartCard {...cards} title={localizeUi("Payments collected")} description="Recorded payments by payment date" rows={collections} empty="Record a payment within the selected period to populate this chart."><Trend data={collections} series={[[ 'payments','Payments' ]]} money/></ChartCard>
      <ChartCard {...cards} title={localizeUi("Delivered stops")} description="Delivered stops from completed plans, by planned date" rows={delivery} empty="Completed delivery plans with delivered stops appear here."><Trend data={delivery} series={[[ 'stops','Delivered stops' ]]}/></ChartCard>
      {[
        ['Purchase receipt value','Accepted quantity at purchase order unit cost by receipt date',report?.detailed?.receiptValue,[['value','Accepted receipt value']],true],
        ['Stock movement activity','Number of inbound and outbound ledger entries by Cairo date',report?.detailed?.stockMoves,[['inbound','Inbound'],['outbound','Outbound']],false],
        ['Completed stock transfers','Posted transfers by receipt date in Cairo',report?.detailed?.transfers,[['value','Completed transfers']],false],
      ].map(([title,description,rows,series,money])=>{
        const dates=withDates(rows,series.map(([key])=>key))
        return <ChartCard {...cards} key={title} title={title} description={description} rows={dates} empty="No records contribute in this period."><Trend data={dates} series={series} money={money} stacked={series.length>1}/></ChartCard>
      })}
      {[
        ['Invoice balance composition','Current allocation, approved credits and outstanding amounts for invoices issued in the selected period',report?.detailed?.invoiceComposition,true],
        ['Delivery stop outcomes',completion ? `${completion} delivered · ${completedStops} of ${outcomeCount} selected stops` : 'Delivered, failed and pending stops on dispatched or completed plans by planned date',outcomes,false],
      ].map(([title,description,rows,money])=><ChartCard {...cards} key={title} title={title} description={description} rows={rows} empty="No records contribute in this period."><Ranking data={rows} money={money}/></ChartCard>)}
      {[
        ['Top products','Issued invoice line value',report?.products,true],
        ['Sales by category','Issued invoice line value',report?.categories,true],
        ['Stock by warehouse','Products currently on hand, counted once per warehouse',report?.warehouses,false],
        ['Receivables aging','Current unpaid issued balances by days past due',report?.receivables,true],
        ['Sales by customer','Invoiced value by issue date, before return credits',report?.detailed?.customers,true],
        ['Purchase receipts by supplier','Posted accepted quantities at purchase order unit cost',report?.detailed?.suppliers,true],
        ['Stock value by category','Current on-hand value at known weighted-average cost',report?.detailed?.inventoryCategories,true],
      ].map(([title,description,data,money]) => <ChartCard {...cards} title={title} description={description} key={title} rows={data} empty="No records contribute to this metric."><Ranking data={data} money={money}/></ChartCard>)}
    </div>
  </>
}
