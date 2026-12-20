import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest } from '../../services/api'


export function ProfitabilityPage() {
  const {t,money:amount,percent,number}=useI18n('analytics')
  const roles = useOutletContext()?.roles || []
  const allowed = roles.some(role => ['MANAGER', 'FINANCE', 'SUPER_ADMIN'].includes(role))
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
    <div className="page-heading"><div><h1>{t('Profitability')}</h1><p>{t("Recorded invoice-line contribution before delivery and return adjustments.")}</p></div></div>
    {allowed ? <>
      <div className="panel demand-filters">
        <label>{t("From")}<input type="date" value={period.from} onChange={event => setPeriod({ ...period, from: event.target.value })} /></label>
        <label>{t("To")}<input type="date" value={period.to} onChange={event => setPeriod({ ...period, to: event.target.value })} /></label>
        <p>{t("Costs use the warehouse weighted-average cost recorded at issue.")}</p>
      </div>
      {error && <p className="module-error" role="alert">{t(error)}</p>}
      {!report && !error && <p role="status">{period.from && period.to ? t("Loading profitability…") : t("Select both period dates.")}</p>}
      {report && <>
        <div className="module-summary">
          <div><div><small>{t('Recorded invoice-line sales')}</small><b>{amount(report.invoicedSales)}</b></div></div>
          <div><div><small>{t('Cost of goods')}</small><b>{amount(report.costOfGoods)}</b></div></div>
          <div><div><small>{t('Gross contribution before returns')}</small><b>{amount(report.grossProfit)}</b></div></div>
          <div><div><small>{t('Invoice-line contribution margin')}</small><b>{report.grossMarginPercent == null ? '—' : percent(report.grossMarginPercent/100)}</b></div></div>
        </div>
        {report.headerLineDifference !== 0 && report.headerLineDifference != null && <p className="procurement-note">{" "+t("Issued invoice headers total")+" "}{amount(report.issuedHeaderSales)}{t(". The difference between headers and recorded lines is")+" "}{amount(report.headerLineDifference)}{t(". Contribution and margin cover the recorded lines only.")+" "}</p>}
        {report.linesWithoutCost > 0 && <p className="procurement-note">{" "+t("Cost is unknown for")+" "}{number(report.linesWithoutCost)}{" "+t("invoice")+" "}{report.linesWithoutCost === 1 ? t("line") : t("lines")}.
        </p>}
        <p className="procurement-note">{t("Recorded delivery cost")+" "}{amount(report.recordedDeliveryCost)}{" "+t("· Approved return credits")+" "}{amount(report.approvedReturnCredits)}</p>
        <p className="procurement-note">{t("Restored sellable cost")+" "}{amount(report.restoredSellableCost)}{" "+t("· Gross after posted returns")+" "}{amount(report.grossAfterPostedReturns)}</p>
        {report.returnsWithoutCapturedCost > 0 && <p className="procurement-note">{t("Some historical returns lack captured restock value.")}</p>}
        {report.damagedCustodyLines > 0 && <p className="procurement-note">{t("Damaged stock remains in custody pending valuation and disposition.")}</p>}
        <section className="panel module-panel" aria-label={t("Product profitability")}>
          <div className="table-scroll"><table className="data-table">
            <thead><tr>{['Product', 'Discounts', 'Invoice-line sales', 'Cost of goods', 'Gross contribution'].map(label =>
              <th key={label} scope="col">{t(label)}</th>)}</tr></thead>
            <tbody>{report.products.length ? report.products.map(product => <tr key={product.productId}>
              <td>{product.productName} ({product.sku})</td><td>{amount(product.discounts)}</td>
              <td>{amount(product.invoicedSales)}</td><td>{amount(product.costOfGoods)}</td><td>{amount(product.grossProfit)}</td>
            </tr>) : <tr><td colSpan={5} className="empty-cell">{t("No issued invoices in this period.")}</td></tr>}</tbody>
          </table></div>
        </section>
      </>}
    </> : <p role="status">{t("Your role does not have access to profitability.")}</p>}
  </main>
}
