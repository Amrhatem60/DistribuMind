import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useState } from 'react'
import { Link, useOutletContext, useParams, useSearchParams } from 'react-router-dom'
import { apiRequest } from '../../services/api'
import { StatStrip } from '../../components/WorkspacePrimitives'
import { ReplenishmentPanel } from '../optimization/ReplenishmentPanel'
import { ProductCapacityRecommendation } from '../optimization/ProductCapacityRecommendation'
import { StockRiskRecommendation } from '../optimization/StockRiskRecommendation'
import './stockHealth.css'

const stockRoles = ['ADMIN', 'MANAGER', 'FINANCE', 'PURCHASING', 'WAREHOUSE', 'SUPER_ADMIN']
const states = {
  LOW_STOCK: ['Low stock', 'warning'], OUT_OF_STOCK: ['Out of stock', 'danger'],
  FULLY_RESERVED: ['Fully reserved', 'warning'], UNKNOWN: ['Unknown balance', 'neutral'],
  NO_THRESHOLD: ['No threshold set', 'neutral'], SUFFICIENT: ['Sufficient', 'success'],
}

function useRead(path) {
  const [state, setState] = useState(null)
  useEffect(() => {
    if (!path) return
    const controller = new AbortController()
    apiRequest(path, { signal: controller.signal }).then(data => {
      if (!controller.signal.aborted) setState({ path, data })
    }).catch(error => {
      if (!controller.signal.aborted) setState({ path, error: error.message })
    })
    return () => controller.abort()
  }, [path])
  return state?.path === path ? state : null
}

export function StockHealthPage() {
  const {t:tr}=useI18n('operations')
  const allowed = useOutletContext()?.roles?.some(role => stockRoles.includes(role))
  const [params, setParams] = useSearchParams()
  const [query, setQuery] = useState(params.get('q') || '')
  const attentionOnly = params.get('attentionOnly') === 'true'
  const q = params.get('q') || ''
  const warehouseId = params.get('warehouseId')
  const scope = warehouseId ? { warehouseId } : {}
  const state = useRead(allowed ? '/inventory/stock-health?' + new URLSearchParams({ q,attentionOnly: String(attentionOnly),...scope }) : null)
  return <div className="page-enter phase-e-stock">
    <header className="workspace-heading"><div><h1>{attentionOnly ? tr("Low stock items") : tr("Stock health")}</h1>
      <p>{tr("Review sellable stock, reservations and reorder levels by warehouse.")}</p></div>
      <Link className="secondary-button" to="/inventory">{tr("Inventory ledger")}</Link></header>
    {!allowed ? <p role="status">{tr("Your role does not have access to this view.")}</p> : <>
      <form className="panel phase-e-stock-filters" onSubmit={event => {
        event.preventDefault()
        setParams({ attentionOnly: String(attentionOnly), q: query.trim(), ...scope })
      }}>
        <label>{tr("Product, SKU or warehouse")}<input value={query} maxLength={150} onChange={event => setQuery(event.target.value)} /></label>
        <button className="secondary-button">{tr("Search stock")}</button>
        <label className="phase-e-stock-toggle"><input type="checkbox" checked={attentionOnly}
          onChange={event => setParams({ attentionOnly: String(event.target.checked), q, ...scope })} />{" "+tr("Low, empty or fully reserved only")}</label>
        {warehouseId && <button type="button" className="secondary-button"
          onClick={() => setParams({ attentionOnly:String(attentionOnly), q })}>{tr("Clear dashboard warehouse filter")}</button>}
      </form>
      <section className="panel"><StockRows state={state} /></section>
    </>}
  </div>
}

export function ProductDetails() {
  const {t:tr,error:localError,unit,number,money,date}=useI18n('operations')
  const { id } = useParams()
  const roles = useOutletContext()?.roles || []
  const allowed = roles.some(role => stockRoles.includes(role))
  const state = useRead('/products/' + encodeURIComponent(id))
  const stock = useRead(allowed ? '/inventory/stock-health?productId=' + encodeURIComponent(id) : null)
  const product = state?.data
  const [historyOpen,setHistoryOpen]=useState(false)
  const purchases=useRead(historyOpen&&allowed?'/purchase-orders?page=0&size=100':null)
  const stockBalances=stock?.data||[]
  return <div className="page-enter phase-e-stock">
    <header className="workspace-heading"><div><h1>{product?.name || tr("Product details")}</h1>
      {product && <p><bdi>{product.sku}</bdi> · <bdi>{product.categoryName}</bdi> · {unit(product.unitName)}</p>}</div>
      <Link className="secondary-button" to="/products">{tr("Back to products")}</Link></header>
    {!state && <p role="status">{tr("Loading product…")}</p>}
    {state?.error && <p className="module-error" role="alert">{localError(state.error)}</p>}
    {product && <section className="panel phase-e-product-description">
      <h2>{tr("Description")}</h2><p>{product.description || tr("No description has been recorded.")}</p>
      <p>{tr("Status")+" "}{product.status === 'ACTIVE' ? tr("Active") : tr("Inactive")}</p>
    </section>}
    {product && allowed && <section className="panel">
      <h2>{tr("Warehouse stock")}</h2><p className="phase-e-stock-note">{tr("The sellable balance excludes units held outside sellable inventory and units in transit.")+" "}{' '}<Link to="/inventory">{tr("View inventory and transfer records")}</Link>.</p>
      {stock?.data&&<StatStrip items={[[ 'Visible stock balances',stockBalances.length],['Out of stock',stockBalances.filter(row=>row.status==='OUT_OF_STOCK').length],['Low stock',stockBalances.filter(row=>row.status==='LOW_STOCK').length],['Fully reserved',stockBalances.filter(row=>row.status==='FULLY_RESERVED').length]]}/>}
      <StockRows state={stock} hideProduct />
      <Link className="secondary-button small-button" to={'/inventory?productId='+encodeURIComponent(id)}>{tr('View inventory and transfer records')}</Link>
    </section>}
    {product&&allowed&&<section className="panel">
      <details onToggle={event=>setHistoryOpen(event.currentTarget.open)}><summary>{tr('Recorded purchasing prices')}</summary>
        <p className="procurement-note">{tr('Recent history is limited to the first 100 authorized records per category. Recorded prices and dates are evidence, not future supplier commitments.')}</p>
        {!purchases&&historyOpen&&<p role="status">{tr('Loading records…')}</p>}
        {purchases?.error&&<p role="alert">{localError(purchases.error)}</p>}
        {purchases?.data&&<>{purchases.data.content.filter(po=>po.items.some(item=>item.productId===id)).map(po=><div key={po.id} className="business-record-section"><strong><bdi>{po.supplierName} · {po.poNumber}</bdi></strong><p>{date(po.orderDate)} · {tr('Expected delivery')}: {date(po.expectedDeliveryDate)}</p>{po.items.filter(item=>item.productId===id).map(item=><p key={item.id}>{number(item.quantity)} × {money(item.unitCost)}</p>)}</div>)}
          {!purchases.data.content.some(po=>po.items.some(item=>item.productId===id))&&<p>{tr('No matching records in the recent authorized selection.')}</p>}</>}
      </details>
      {roles.some(role=>['MANAGER','FINANCE','SUPER_ADMIN'].includes(role))&&<Link className="secondary-button small-button" to={'/analytics/intelligence?product='+encodeURIComponent(id)}>{tr('Recorded sales information')}</Link>}
    </section>}
    {product&&roles.some(role=>['MANAGER','PURCHASING','SUPER_ADMIN'].includes(role))&&<section className="panel">
      <h2>{tr("Inventory planning")}</h2><p>{tr('Review purchasing and stock decisions using authorized records and explicit assumptions. Recommendations require human review.')}</p>
      <ReplenishmentPanel key={'replenishment-'+id} productId={id}/>
      <Link className="secondary-button" to={'/demand-planning?productId='+encodeURIComponent(id)}>{tr('Open Forecasting')}</Link>
      {roles.some(role=>['MANAGER','SUPER_ADMIN'].includes(role))&&<Link className="secondary-button" to={'/operations-research?type=WAREHOUSE&productId='+encodeURIComponent(id)}>{tr("Plan warehouse allocation")}</Link>}
      {roles.some(role=>['MANAGER','SUPER_ADMIN'].includes(role))&&<Link className="secondary-button" to={'/operations-research?procurement=supplier&productId='+encodeURIComponent(id)}>{tr("Compare recorded supplier prices")}</Link>}
      {roles.some(role=>['MANAGER','SUPER_ADMIN'].includes(role))&&<ProductCapacityRecommendation key={'capacity-'+id} productId={id}/>}
      {roles.some(role=>['MANAGER','SUPER_ADMIN'].includes(role))&&<StockRiskRecommendation key={'risk-'+id} productId={id}/>}
    </section>}
  </div>
}

function StockRows({ state, hideProduct = false }) {
  const {t:tr,error:localError,number,unit}=useI18n('operations')
  if (!state) return <p role="status">{tr("Loading warehouse stock…")}</p>
  if (state.error) return <p className="module-error" role="alert">{localError(state.error)}</p>
  if (!state.data.length) return <p className="empty-cell">{tr("No visible warehouse balances match this view.")}</p>
  return <div className="table-scroll" role="region" aria-label={tr("Warehouse stock")} tabIndex={0}>
    <table className="data-table"><thead><tr>{[...(!hideProduct ? ['SKU and product'] : []), 'Warehouse', 'Unit',
      'Physical sellable', 'Reserved', 'Available', 'Reorder level', 'Status','Actions'].map(label =>
      <th key={label} scope="col">{tr(label)}</th>)}</tr></thead>
      <tbody>{state.data.map(row => {
        const [label, tone] = states[row.status] || states.UNKNOWN
        return <tr key={row.warehouseId + '/' + row.productId}>
          {!hideProduct && <td><Link to={'/products/' + row.productId}>{row.sku} · {row.productName}</Link></td>}
          <td><bdi>{row.warehouseName}</bdi></td><td>{unit(row.unit)}</td>
          {[row.quantity, row.reservedQuantity, row.availableQuantity, row.reorderLevel].map((value, index) =>
            <td key={index}>{value==null?'—':number(value)}</td>)}
          <td><span className={'badge ' + tone}>{tr(label)}</span></td>
          <td><Link className="secondary-button small-button" to={'/inventory?productId='+encodeURIComponent(row.productId)+'&warehouseId='+encodeURIComponent(row.warehouseId)}>{tr('View stock')}</Link></td>
        </tr>
      })}</tbody></table>
  </div>
}
