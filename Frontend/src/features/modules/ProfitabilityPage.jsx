import { useEffect, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest } from '../../services/api'

const currency = new Intl.NumberFormat(undefined, { style: 'currency', currency: 'EGP' })
const amount = value => value == null ? 'Unavailable' : currency.format(value)

export function ProfitabilityPage() {
  const roles = useOutletContext()?.roles || []
  const allowed = roles.includes('MANAGER') || roles.includes('FINANCE')
  const [period, setPeriod] = useState(() => {
    const to = new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Cairo' }).format(new Date())
    return { from: `${to.slice(0, 7)}-01`, to }
  })
  const [report, setReport] = useState(null)
  const [error, setError] = useState('')

  useEffect(() => {
    if (!allowed || !period.from || !period.to) return
    const request = new AbortController()
    setReport(null)
    setError('')
    apiRequest(`/analytics/profitability?${new URLSearchParams(period)}`, { signal: request.signal })
      .then(value => { if (!request.signal.aborted) setReport(value) })
      .catch(cause => { if (!request.signal.aborted) setError(cause.message) })
    return () => request.abort()
  }, [allowed, period])

  return <main className="page-enter">
    <div className="page-heading"><div><h1>Profitability</h1><p>Gross profit on issued invoices before delivery and return adjustments.</p></div></div>
    {allowed ? <>
      <div className="panel demand-filters">
        <label>From<input type="date" value={period.from} onChange={event => setPeriod({ ...period, from: event.target.value })} /></label>
        <label>To<input type="date" value={period.to} onChange={event => setPeriod({ ...period, to: event.target.value })} /></label>
        <p>Costs use the warehouse weighted-average cost recorded at issue.</p>
      </div>
      {error && <p className="module-error" role="alert">{error}</p>}
      {!report && !error && <p role="status">{period.from && period.to ? 'Loading profitability…' : 'Select both period dates.'}</p>}
      {report && <>
        <div className="module-summary">
          <div><div><small>Invoiced sales</small><b>{amount(report.invoicedSales)}</b></div></div>
          <div><div><small>Cost of goods</small><b>{amount(report.costOfGoods)}</b></div></div>
          <div><div><small>Gross profit before returns</small><b>{amount(report.grossProfit)}</b></div></div>
          <div><div><small>Gross margin</small><b>{report.grossMarginPercent == null ? '—' : `${report.grossMarginPercent}%`}</b></div></div>
        </div>
        {report.linesWithoutCost > 0 && <p className="procurement-note">
          Cost is unknown for {report.linesWithoutCost} invoice {report.linesWithoutCost === 1 ? 'line' : 'lines'}.
        </p>}
        <p className="procurement-note">Recorded delivery cost {amount(report.recordedDeliveryCost)} · Approved return credits {amount(report.approvedReturnCredits)}</p>
        <p className="procurement-note">Restored sellable cost {amount(report.restoredSellableCost)} · Gross after posted returns {amount(report.grossAfterPostedReturns)}</p>
        {report.returnsWithoutCapturedCost > 0 && <p className="procurement-note">Some historical returns lack captured restock value.</p>}
        {report.damagedCustodyLines > 0 && <p className="procurement-note">Damaged stock remains in custody pending valuation and disposition.</p>}
        <section className="panel module-panel" aria-label="Product profitability">
          <div className="table-scroll"><table className="data-table">
            <thead><tr>{['Product', 'Discounts', 'Invoiced sales', 'Cost of goods', 'Gross profit'].map(label =>
              <th key={label} scope="col">{label}</th>)}</tr></thead>
            <tbody>{report.products.length ? report.products.map(product => <tr key={product.productId}>
              <td>{product.productName} ({product.sku})</td><td>{amount(product.discounts)}</td>
              <td>{amount(product.invoicedSales)}</td><td>{amount(product.costOfGoods)}</td><td>{amount(product.grossProfit)}</td>
            </tr>) : <tr><td colSpan={5} className="empty-cell">No issued invoices in this period.</td></tr>}</tbody>
          </table></div>
        </section>
      </>}
    </> : <p role="status">Your role does not have access to profitability.</p>}
  </main>
}
