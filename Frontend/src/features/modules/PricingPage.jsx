import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest, listAllPages } from '../../services/api'

export function PricingPage() {
  const {t:tr,error:localError,date}=useI18n('operations')
  const roles = useOutletContext()?.roles || []
  const manager = roles.some(role => ['MANAGER','SUPER_ADMIN'].includes(role))
  const allowed = roles.some(role => ['MANAGER', 'PURCHASING', 'SALES_REP', 'FINANCE', 'SUPER_ADMIN'].includes(role))
  const [lists, setLists] = useState(null)
  const [products, setProducts] = useState([])
  const [customers, setCustomers] = useState([])
  const [customerFilter, setCustomerFilter] = useState('')
  const [revision, setRevision] = useState(0)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [record, setRecord] = useState(null)
  const [loadingDetail, setLoadingDetail] = useState(false)

  useEffect(() => {
    if (!allowed) return
    let active = true
    Promise.all([listAllPages('/products'), listAllPages('/customers')])
      .then(([productRows, customerRows]) => {
        if (active) { setProducts(productRows); setCustomers(customerRows) }
      }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [allowed])

  useEffect(() => {
    if (!allowed) return
    const controller = new AbortController()
    const query = customerFilter ? `?${new URLSearchParams({ customerId: customerFilter })}` : ''
    setLists(null)
    setError('')
    apiRequest(`/price-lists${query}`, { signal: controller.signal }).then(result => {
      if (!controller.signal.aborted) setLists(result)
    }).catch(cause => { if (!controller.signal.aborted) setError(cause.message) })
    return () => controller.abort()
  }, [allowed, customerFilter, revision])

  async function openList(id) {
    setNotice('')
    setError('')
    if (!id) { setRecord({ priceList: { active: true }, items: [] }); return }
    setLoadingDetail(true)
    try { setRecord(await apiRequest(`/price-lists/${id}`)) }
    catch (cause) { setError(cause.message) }
    finally { setLoadingDetail(false) }
  }

  const shown = lists?.filter(list => !customerFilter || list.customerId == null || list.customerId === customerFilter)
  return <div className="page-enter">
    <div className="page-heading">
      <div><h1>{tr("Price Lists")}</h1><p>{tr("Manage wholesale prices and look up the price for a customer and quantity.")}</p></div>
      {manager && <button className="primary-button" onClick={() => openList()}>{tr("New price list")}</button>}
    </div>
    {allowed ? <>
      <QuoteForm products={products} customers={customers} />
      <section className="panel module-panel" aria-label={tr("Price lists")}>
        <div className="table-toolbar modal-fields inventory-toolbar">
          <label>{tr("Customer")}<select value={customerFilter} onChange={event => setCustomerFilter(event.target.value)}>
            <option value="">{tr("All accessible lists")}</option>
            {customers.map(customer => <option key={customer.id} value={customer.id}>{customer.name}</option>)}
          </select></label>
          <button className="secondary-button small-button" onClick={() => setRevision(value => value + 1)}>{tr("Refresh")}</button>
        </div>
        {error && <p className="module-error" role="alert">{localError(error)}</p>}
        {notice && <p className="procurement-success" role="status">{localError(notice)}</p>}
        <div className="table-scroll"><table className="data-table">
          <thead><tr>{['Name', 'Customer', 'Currency', 'Valid from', 'Valid through', 'Status', 'Actions'].map(title =>
            <th scope="col" key={title}>{tr(title)}</th>)}</tr></thead>
          <tbody>{shown?.length ? shown.map(list => <tr key={list.id}>
            <td>{list.name}</td>
            <td>{list.customerId ? customers.find(customer => customer.id === list.customerId)?.name || tr("Customer-specific") : tr("General")}</td>
            <td>{list.currency}</td><td>{list.validFrom?date(list.validFrom):'—'}</td><td>{list.validTo?date(list.validTo):'—'}</td>
            <td><span className={`badge ${list.active ? 'success' : 'neutral'}`}>{list.active ? tr("Active") : tr("Inactive")}</span></td>
            <td><button className="secondary-button small-button" disabled={loadingDetail}
              onClick={() => openList(list.id)}>{manager ? tr("Edit") : tr("View tiers")}</button></td>
          </tr>) : <tr><td colSpan={7} className="empty-cell">
            {error ? tr("Unable to load pricing.") : lists ? tr("No price lists found.") : tr("Loading price lists…")}
          </td></tr>}</tbody>
        </table></div>
      </section>
    </> : <p role="status">{tr("Your role does not have access to price lists.")}</p>}
    {record && <PriceListDialog record={record} products={products} customers={customers} manager={manager}
      onClose={() => setRecord(null)} onSaved={() => {
        setRecord(null)
        setNotice('Price list saved.')
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function QuoteForm({ products, customers }) {
  const {t:tr,error:localError,number}=useI18n('operations')
  const [quote, setQuote] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  async function submit(event) {
    event.preventDefault()
    setLoading(true)
    setError('')
    setQuote(null)
    const params = new URLSearchParams(new FormData(event.currentTarget))
    if (!params.get('customerId')) params.delete('customerId')
    try { setQuote(await apiRequest(`/pricing/quote?${params}`)) }
    catch (cause) { setError(cause.message) }
    finally { setLoading(false) }
  }
  return <form className="panel demand-filters" onSubmit={submit} onChange={() => { setQuote(null); setError('') }}>
    <label>{tr("Customer")}<select name="customerId">
      <option value="">{tr("General price")}</option>
      {customers.filter(customer => customer.active).map(customer => <option key={customer.id} value={customer.id}>{customer.name}</option>)}
    </select></label>
    <label>{tr("Product")}<select name="productId" required>
      <option value="">{tr("Select…")}</option>
      {products.filter(product => product.status === 'ACTIVE').map(product =>
        <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
    </select></label>
    <label>{tr("Quantity")}<input name="quantity" type="number" min="0.001" step="0.001" required /></label>
    <label>{tr("Order date")}<input name="date" type="date" required /></label>
    <button className="secondary-button" disabled={loading}>{loading ? tr("Looking up…") : tr("Look up price")}</button>
    {error && <p role="alert">{localError(error)}</p>}
    {quote && <p role="status">{number(quote.unitPrice,{style:'currency',currency:quote.currency,maximumFractionDigits:2})}{" "+tr("per unit ·")+" "}{quote.priceListName}{" "+tr("· Minimum")+" "}{number(quote.minQty)}</p>}
  </form>
}

function PriceListDialog({ record, products, customers, manager, onClose, onSaved }) {
  const {t:tr,error:localError,number}=useI18n('operations')
  const dialog = useRef(null)
  const { priceList, items } = record
  const nextKey = useRef(items.length)
  const [tiers, setTiers] = useState(() => items.map((item, key) => ({ ...item, key })))
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    return () => { if (element.open) element.close() }
  }, [])

  async function save(event) {
    event.preventDefault()
    setError('')
    setSaving(true)
    const fields = new FormData(event.currentTarget)
    const payload = {
      name: fields.get('name'),
      customerId: fields.get('customerId') || null,
      validFrom: fields.get('validFrom') || null,
      validTo: fields.get('validTo') || null,
      active: fields.has('active'),
      items: tiers.map(({ key }) => ({
        productId: fields.get(`product-${key}`), minQty: fields.get(`quantity-${key}`), unitPrice: fields.get(`price-${key}`),
      })),
    }
    try {
      await apiRequest(priceList.id ? `/price-lists/${priceList.id}` : '/price-lists', {
        method: priceList.id ? 'PATCH' : 'POST', body: JSON.stringify(payload),
      })
      onSaved()
    } catch (cause) {
      setError(cause.message)
    } finally { setSaving(false) }
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="price-list-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={save}>
      <div className="modal-head"><h2 id="price-list-title">{priceList.name || tr("New price list")}</h2></div>
      {manager ? <>
        <div className="modal-fields">
          <label>{tr("Name")}<input name="name" maxLength={150} required defaultValue={priceList.name} /></label>
          <label>{tr("Customer")}<select name="customerId" defaultValue={priceList.customerId || ''}>
            <option value="">{tr("General price list")}</option>
            {customers.filter(customer => customer.active || customer.id === priceList.customerId).map(customer =>
              <option key={customer.id} value={customer.id}>{customer.name}</option>)}
          </select></label>
          <label>{tr("Valid from")}<input name="validFrom" type="date" defaultValue={priceList.validFrom || ''} /></label>
          <label>{tr("Valid through")}<input name="validTo" type="date" defaultValue={priceList.validTo || ''} /></label>
        </div>
        <label className="procurement-note"><input name="active" type="checkbox" defaultChecked={priceList.active} />{" "+tr("Active")}</label>
        {tiers.map(({ key, productId, minQty, unitPrice }, index) => <fieldset key={key} className="procurement-line modal-fields">
          <legend>{tr("Tier")+" "}{index + 1}</legend>
          <label>{tr("Product")}<select name={`product-${key}`} required defaultValue={productId || ''}>
            <option value="">{tr("Select…")}</option>
            {products.filter(product => product.status === 'ACTIVE' || product.id === productId).map(product =>
              <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
          </select></label>
          <label>{tr("Minimum quantity")}<input name={`quantity-${key}`} type="number" min="0" step="0.001" required defaultValue={minQty ?? 0} /></label>
          <label>{tr("Unit price")}<input name={`price-${key}`} type="number" min="0" step="0.01" required defaultValue={unitPrice} /></label>
          <button type="button" className="secondary-button" onClick={() => setTiers(current => current.filter(tier => tier.key !== key))}>{tr("Remove tier")}</button>
        </fieldset>)}
        <button type="button" className="secondary-button" onClick={() => {
          const key = nextKey.current++
          setTiers(current => [...current, { key }])
        }}>{tr("Add tier")}</button>
      </> : <ul className="procurement-items">
        {tiers.map(item => <li key={item.key}>
          <strong>{products.find(product => product.id === item.productId)?.name || item.productId}</strong>
          <span>{tr("Minimum")+" "}{number(item.minQty)} · {number(item.unitPrice,{style:'currency',currency:priceList.currency,maximumFractionDigits:2})}</span>
        </li>)}
        {!tiers.length && <li>{tr("No tiers configured.")}</li>}
      </ul>}
      {error && <p className="error-text" role="alert">{localError(error)}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" onClick={onClose} disabled={saving}>{tr("Close")}</button>
        {manager && <button className="primary-button" disabled={saving}>{saving ? tr("Saving…") : tr("Save price list")}</button>}
      </div>
    </form>
  </dialog>
}
