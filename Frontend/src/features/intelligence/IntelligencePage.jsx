import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useState } from 'react'
import { useOutletContext, useSearchParams } from 'react-router-dom'
import { apiRequest } from '../../services/api'
import { FinancialCalculators } from './FinancialCalculators'
import { BusinessReport, ProfitabilityReport, ReceivablesReport } from './Reports'
import { today } from './reportUi'
import './intelligence.css'

const endpoint = '/analytics/intelligence'
const tabs = ['Business analytics', 'Profitability', 'Receivables & cash', 'Time value of money', 'Early payment']
const filters = [['warehouse', 'Warehouse', 'warehouses'], ['product', 'Product', 'products'], ['customer', 'Customer', 'customers']]

function initialPeriod(params) {
  const to = today()
  const start = new Date(`${to}T12:00:00Z`)
  start.setUTCDate(start.getUTCDate() - 89)
  if (/^\d{4}-\d{2}-\d{2}$/.test(params.get('from')) && /^\d{4}-\d{2}-\d{2}$/.test(params.get('to'))) {
    return {from:params.get('from'),to:params.get('to'),warehouse:params.get('warehouse') || '',product:params.get('product')||'',customer:params.get('customer')||''}
  }
  return { from: start.toISOString().slice(0, 10), to, warehouse: params.get('warehouse')||'', product: params.get('product')||'', customer: params.get('customer')||'' }
}

export default function IntelligencePage() {
  const {t:bt}=useI18n('biSuite')
  const user = useOutletContext()
  const [params] = useSearchParams()
  const allowed = user?.roles?.some((role) => ['MANAGER', 'FINANCE', 'SUPER_ADMIN'].includes(role))
  const [active, setActive] = useState(() => ({profitability:1,receivables:2})[params.get('view')] || 0)
  const [form, setForm] = useState(() => initialPeriod(params))
  const [request, setRequest] = useState(() => ({ filters: initialPeriod(params) }))
  const [response, setResponse] = useState(null)
  const current = response?.request === request ? response : null
  const update = (event) => setForm({ ...form, [event.target.name]: event.target.value })
  useEffect(() => {
    if (!allowed) return
    const controller = new AbortController()
    const params = new URLSearchParams(Object.entries(request.filters).filter(([, value]) => value))
    apiRequest(`${endpoint}?${params}`, { signal: controller.signal })
      .then((data) => { if (!controller.signal.aborted) setResponse({ request, data }) })
      .catch((error) => { if (!controller.signal.aborted) setResponse({ request, error: error.message }) })
    return () => controller.abort()
  }, [allowed, request])

  if (!allowed) return <p role="alert">{bt("Business intelligence requires Manager, Finance, or Super Admin access.")}</p>
  const choices = response?.data?.choices
  return <main className="bi" aria-labelledby="bi-title">
    <header className="bi-header"><h1 id="bi-title">{bt("Business & financial intelligence")}</h1>
      <p>{bt("ERP performance, collection risk and financial scenarios in EGP.")}</p></header>
    <nav aria-label={bt("Intelligence views")} className="bi-tabs">{tabs.map((label, index) => <button
      key={label} type="button" aria-pressed={active === index} onClick={() => setActive(index)}>{bt(label)}</button>)}</nav>
    {active < 3 && <form className="bi-filters" onSubmit={(event) => { event.preventDefault(); setRequest({ filters: form }) }}>
      <label>{bt("From")}<input type="date" name="from" required value={form.from} max={form.to} onChange={update} /></label>
      <label>{bt("Through")}<input type="date" name="to" required value={form.to} min={form.from} onChange={update} /></label>
      {filters.map(([name, label, key]) => <label key={name}>{bt(label)}<select name={name} value={form[name]} onChange={update}>
        <option value="">{bt("All")}</option>{choices?.[key].map((choice) => <option key={choice.id} value={choice.id}>{choice.label}</option>)}
      </select></label>)}
      <button className="bi-primary">{bt("Apply filters")}</button>
    </form>}
    {active < 3 && !current && <p role="status" className="bi-state">{bt("Loading authorized ERP records…")}</p>}
    {active < 3 && current?.error && <p role="alert" className="bi-error">{bt(current.error)}</p>}
    {active < 3 && current?.data && <>
      <p className="bi-period">{bt("Activity from")+" "}{current.data.from}{" "+bt("through")+" "}{current.data.to}{bt(". Current balances as of")+" "}{current.data.asOf}{" "+bt("(Cairo).")}</p>
      {active === 0 && <BusinessReport data={current.data} filters={request.filters} />}
      {active === 1 && <ProfitabilityReport sales={current.data.sales} />}
      {active === 2 && <ReceivablesReport data={current.data} filters={request.filters} />}
    </>}
    <div hidden={active !== 3}><FinancialCalculators endpoint={endpoint} /></div>
    <div hidden={active !== 4}><FinancialCalculators endpoint={endpoint} early /></div>
  </main>
}
