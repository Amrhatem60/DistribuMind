import { useEffect, useRef, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest, listAllPages } from '../../services/api'

export function PricingPage() {
  const roles = useOutletContext()?.roles || []
  const manager = roles.includes('MANAGER')
  const allowed = roles.some(role => ['MANAGER', 'PURCHASING', 'SALES_REP', 'FINANCE'].includes(role))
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
      <div><h1>Price Lists</h1><p>Manage wholesale prices and look up the price for a customer and quantity.</p></div>
      {manager && <button className="primary-button" onClick={() => openList()}>New price list</button>}
    </div>
    {allowed ? <>
      <QuoteForm products={products} customers={customers} />
      <section className="panel module-panel" aria-label="Price lists">
        <div className="table-toolbar modal-fields inventory-toolbar">
          <label>Customer<select value={customerFilter} onChange={event => setCustomerFilter(event.target.value)}>
            <option value="">All accessible lists</option>
            {customers.map(customer => <option key={customer.id} value={customer.id}>{customer.name}</option>)}
          </select></label>
          <button className="secondary-button small-button" onClick={() => setRevision(value => value + 1)}>Refresh</button>
        </div>
        {error && <p className="module-error" role="alert">{error}</p>}
        {notice && <p className="procurement-success" role="status">{notice}</p>}
        <div className="table-scroll"><table className="data-table">
          <thead><tr>{['Name', 'Customer', 'Currency', 'Valid from', 'Valid through', 'Status', 'Actions'].map(title =>
            <th scope="col" key={title}>{title}</th>)}</tr></thead>
          <tbody>{shown?.length ? shown.map(list => <tr key={list.id}>
            <td>{list.name}</td>
            <td>{list.customerId ? customers.find(customer => customer.id === list.customerId)?.name || 'Customer-specific' : 'General'}</td>
            <td>{list.currency}</td><td>{list.validFrom || '—'}</td><td>{list.validTo || '—'}</td>
            <td><span className={`badge ${list.active ? 'success' : 'neutral'}`}>{list.active ? 'Active' : 'Inactive'}</span></td>
            <td><button className="secondary-button small-button" disabled={loadingDetail}
              onClick={() => openList(list.id)}>{manager ? 'Edit' : 'View tiers'}</button></td>
          </tr>) : <tr><td colSpan={7} className="empty-cell">
            {error ? 'Unable to load pricing.' : lists ? 'No price lists found.' : 'Loading price lists…'}
          </td></tr>}</tbody>
        </table></div>
      </section>
    </> : <p role="status">Your role does not have access to price lists.</p>}
    {record && <PriceListDialog record={record} products={products} customers={customers} manager={manager}
      onClose={() => setRecord(null)} onSaved={() => {
        setRecord(null)
        setNotice('Price list saved.')
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function QuoteForm({ products, customers }) {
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
    <label>Customer<select name="customerId">
      <option value="">General price</option>
      {customers.filter(customer => customer.active).map(customer => <option key={customer.id} value={customer.id}>{customer.name}</option>)}
    </select></label>
    <label>Product<select name="productId" required>
      <option value="">Select…</option>
      {products.filter(product => product.status === 'ACTIVE').map(product =>
        <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
    </select></label>
    <label>Quantity<input name="quantity" type="number" min="0.001" step="0.001" required /></label>
    <label>Order date<input name="date" type="date" required /></label>
    <button className="secondary-button" disabled={loading}>{loading ? 'Looking up…' : 'Look up price'}</button>
    {error && <p role="alert">{error}</p>}
    {quote && <p role="status">{quote.currency} {quote.unitPrice.toFixed(2)} per unit · {quote.priceListName} · Minimum {quote.minQty}</p>}
  </form>
}

function PriceListDialog({ record, products, customers, manager, onClose, onSaved }) {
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
      <div className="modal-head"><h2 id="price-list-title">{priceList.name || 'New price list'}</h2></div>
      {manager ? <>
        <div className="modal-fields">
          <label>Name<input name="name" maxLength={150} required defaultValue={priceList.name} /></label>
          <label>Customer<select name="customerId" defaultValue={priceList.customerId || ''}>
            <option value="">General price list</option>
            {customers.filter(customer => customer.active || customer.id === priceList.customerId).map(customer =>
              <option key={customer.id} value={customer.id}>{customer.name}</option>)}
          </select></label>
          <label>Valid from<input name="validFrom" type="date" defaultValue={priceList.validFrom || ''} /></label>
          <label>Valid through<input name="validTo" type="date" defaultValue={priceList.validTo || ''} /></label>
        </div>
        <label className="procurement-note"><input name="active" type="checkbox" defaultChecked={priceList.active} /> Active</label>
        {tiers.map(({ key, productId, minQty, unitPrice }, index) => <fieldset key={key} className="procurement-line modal-fields">
          <legend>Tier {index + 1}</legend>
          <label>Product<select name={`product-${key}`} required defaultValue={productId || ''}>
            <option value="">Select…</option>
            {products.filter(product => product.status === 'ACTIVE' || product.id === productId).map(product =>
              <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
          </select></label>
          <label>Minimum quantity<input name={`quantity-${key}`} type="number" min="0" step="0.001" required defaultValue={minQty ?? 0} /></label>
          <label>Unit price<input name={`price-${key}`} type="number" min="0" step="0.01" required defaultValue={unitPrice} /></label>
          <button type="button" className="secondary-button" onClick={() => setTiers(current => current.filter(tier => tier.key !== key))}>Remove tier</button>
        </fieldset>)}
        <button type="button" className="secondary-button" onClick={() => {
          const key = nextKey.current++
          setTiers(current => [...current, { key }])
        }}>Add tier</button>
      </> : <ul className="procurement-items">
        {tiers.map(item => <li key={item.key}>
          <strong>{products.find(product => product.id === item.productId)?.name || item.productId}</strong>
          <span>Minimum {item.minQty} · {priceList.currency} {item.unitPrice.toFixed(2)}</span>
        </li>)}
        {!tiers.length && <li>No tiers configured.</li>}
      </ul>}
      {error && <p className="error-text" role="alert">{error}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" onClick={onClose} disabled={saving}>Close</button>
        {manager && <button className="primary-button" disabled={saving}>{saving ? 'Saving…' : 'Save price list'}</button>}
      </div>
    </form>
  </dialog>
}
