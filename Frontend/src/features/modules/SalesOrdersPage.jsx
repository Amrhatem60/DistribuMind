import { useEffect, useRef, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest, listAllPages } from '../../services/api'

const titles = { new: 'New sales order', edit: 'Edit draft', view: 'Sales order', confirm: 'Confirm order',
  cancel: 'Cancel order', fulfil: 'Post fulfilment', history: 'Fulfilment history' }
const currency = new Intl.NumberFormat(undefined, { style: 'currency', currency: 'EGP' })

export function SalesOrdersPage({ fulfilmentMode = false }) {
  const roles = useOutletContext()?.roles || []
  const manager = roles.includes('MANAGER')
  const canWrite = !fulfilmentMode && (manager || roles.includes('SALES_REP'))
  const canFulfil = fulfilmentMode && roles.includes('WAREHOUSE')
  const canRead = manager || roles.some(role => ['WAREHOUSE', 'FINANCE', 'DELIVERY_COORDINATOR', 'SALES_REP'].includes(role))
  const needsCustomers = manager || roles.includes('SALES_REP') || roles.includes('FINANCE')
  const [records, setRecords] = useState(null)
  const [options, setOptions] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [operation, setOperation] = useState(null)
  const [opening, setOpening] = useState(false)
  const [page, setPage] = useState(0)
  const [revision, setRevision] = useState(0)

  useEffect(() => {
    if (!canRead) return
    let active = true
    Promise.all([listAllPages('/products'), apiRequest(needsCustomers ? '/warehouses/operational-options' : '/warehouses'), needsCustomers ? listAllPages('/customers') : []])
      .then(([products, warehouses, customers]) => {
        if (active) setOptions({ products, warehouses, customers })
      }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [canRead, needsCustomers])

  useEffect(() => {
    if (!canRead) return
    const controller = new AbortController()
    setRecords(null)
    setError('')
    apiRequest(`/sales-orders?page=${page}&size=20&fulfilmentQueue=${fulfilmentMode}`, { signal: controller.signal })
      .then(rows => { if (!controller.signal.aborted) setRecords(rows) })
      .catch(cause => { if (!controller.signal.aborted) setError(cause.message) })
    return () => controller.abort()
  }, [canRead, page, revision, fulfilmentMode])

  async function open(action, id) {
    setNotice('')
    setError('')
    setOpening(true)
    try {
      const [detail, history] = await Promise.all([
        id ? apiRequest(`/sales-orders/${id}`) : null,
        action === 'history' ? apiRequest(`/sales-orders/${id}/fulfilments`) : [],
      ])
      setOperation({ action, detail, history })
    } catch (cause) { setError(cause.message) }
    finally { setOpening(false) }
  }

  return <div className="page-enter">
    <div className="page-heading">
      <div><h1>{fulfilmentMode ? 'Fulfilment' : 'Sales Orders'}</h1>
        <p>{fulfilmentMode ? 'Issue stock against confirmed sales orders.' : 'Price orders, review stock and credit, and confirm customer commitments.'}</p></div>
      {canWrite && <button className="primary-button" onClick={() => open('new')} disabled={opening}>New sales order</button>}
    </div>
    {canRead ? <section className="panel module-panel">
      {error && <p role="alert" className="module-error">{error}</p>}
      {notice && <p role="status" className="procurement-success">{notice}</p>}
      <div className="table-scroll"><table className="data-table">
        <thead><tr>{['Order', 'Customer', 'Order date', 'Payment', 'Total', 'Status', 'Actions'].map(label =>
          <th scope="col" key={label}>{label}</th>)}</tr></thead>
        <tbody>{records?.length ? records.map(row => <tr key={row.id}>
          <td>{row.orderNumber}</td><td>{options?.customers.find(customer => customer.id === row.customerId)?.name || row.customerId}</td>
          <td>{row.orderDate}</td><td>{row.paymentType}</td><td>{currency.format(row.totalAmount)}</td>
          <td>{row.status.replaceAll('_', ' ')}</td>
          <td><div className="toolbar-actions">
            <button className="secondary-button small-button" onClick={() => open(fulfilmentMode ? 'history' : 'view', row.id)} disabled={opening}>
              {fulfilmentMode ? 'History' : 'View'}</button>
            {canFulfil && row.status !== 'FULFILLED' &&
              <button className="secondary-button small-button" onClick={() => open('fulfil', row.id)} disabled={opening}>Post fulfilment</button>}
            {canWrite && row.status === 'DRAFT' && <>
              <button className="secondary-button small-button" onClick={() => open('edit', row.id)} disabled={opening}>Edit draft</button>
              <button className="secondary-button small-button" onClick={() => open('confirm', row.id)} disabled={opening}>Confirm</button>
            </>}
            {canWrite && ['DRAFT', 'CONFIRMED'].includes(row.status) &&
              <button className="secondary-button small-button" onClick={() => open('cancel', row.id)} disabled={opening}>Cancel order</button>}
          </div></td>
        </tr>) : <tr><td className="empty-cell" colSpan={7}>
          {error ? 'Unable to load sales orders.' : records ? 'No sales orders found.' : 'Loading sales orders…'}
        </td></tr>}</tbody>
      </table></div>
      <div className="table-footer">
        <span>Page {page + 1}</span>
        <div><button disabled={!records || page === 0} onClick={() => setPage(value => value - 1)}>Previous</button>
          <button disabled={records?.length !== 20} onClick={() => setPage(value => value + 1)}>Next</button></div>
      </div>
    </section> : <p role="status">Your role does not have access to sales orders.</p>}
    {operation && <SalesOrderDialog {...operation} options={options} manager={manager}
      onClose={() => setOperation(null)} onSaved={order => {
        setOperation(null)
        setNotice(`${order.orderNumber || order.number} · ${order.status.toLowerCase()}`)
        setPage(0)
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function SalesOrderDialog({ action, detail, history, options, manager, onClose, onSaved }) {
  const dialog = useRef(null)
  const order = detail?.order
  const draft = action === 'new' || action === 'edit'
  const viewing = action === 'view' || action === 'history'
  const issuing = action === 'fulfil'
  const issueKey = useRef(null)
  const nextLine = useRef(detail?.items.length || 1)
  const [lines, setLines] = useState(() => detail?.items.map((line, key) => ({ ...line, key })) || [{ key: 0 }])
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const today = new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Cairo' }).format(new Date())

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    return () => { if (element.open) element.close() }
  }, [])

  async function submit(event) {
    event.preventDefault()
    if (viewing) return
    setError('')
    setSaving(true)
    const fields = new FormData(event.currentTarget)
    const path = order ? `/sales-orders/${order.id}` : '/sales-orders'
    let body = draft ? {
      customerId: fields.get('customerId'), warehouseId: fields.get('warehouseId'),
      orderDate: fields.get('orderDate'), requiredDate: fields.get('requiredDate') || null,
      paymentType: fields.get('paymentType'),
      items: lines.map(({ key }) => ({
        productId: fields.get(`product-${key}`), quantity: fields.get(`quantity-${key}`),
        discount: fields.get(`discount-${key}`) || null,
      })),
    } : Object.fromEntries(fields)
    if (issuing) {
      const items = detail.items.flatMap(line => {
        const quantity = fields.get(`issue-${line.id}`)
        return quantity ? [{ orderItemId: line.id, quantity }] : []
      })
      if (!items.length) {
        setError('Enter a quantity for at least one item.')
        setSaving(false)
        return
      }
      issueKey.current ||= crypto.randomUUID()
      body = { items, expectedVersion: order.version }
    }
    try {
      const response = await apiRequest(draft ? path : `${path}/${action}`, {
        method: action === 'edit' ? 'PATCH' : 'POST', body: JSON.stringify(body),
        headers: issuing ? { 'Idempotency-Key': issueKey.current } : undefined,
      })
      onSaved(response.order || response)
    } catch (cause) { setError(cause.message) }
    finally { setSaving(false) }
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="sales-order-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={submit}>
      <div className="modal-head"><h2 id="sales-order-title">{titles[action]}{order && ` · ${order.orderNumber}`}</h2></div>
      {draft && !options && <p role="status" className="procurement-note">Loading form choices…</p>}
      {draft && options && <>
        <div className="modal-fields">
          <label>Customer<select name="customerId" required defaultValue={order?.customerId || ''}>
            <option value="">Select…</option>
            {options.customers.filter(row => row.active).map(row => <option key={row.id} value={row.id}>{row.name}</option>)}
          </select></label>
          <label>Warehouse<select name="warehouseId" required defaultValue={order?.warehouseId || ''}>
            <option value="">Select…</option>
            {options.warehouses.map(row => <option key={row.id} value={row.id}>{row.name}</option>)}
          </select></label>
          <label>Order date<input name="orderDate" type="date" defaultValue={order?.orderDate || today} required /></label>
          <label>Required date<input name="requiredDate" type="date" defaultValue={order?.requiredDate || ''} /></label>
          <label>Payment type<select name="paymentType" defaultValue={order?.paymentType || 'CREDIT'}>
            <option value="CREDIT">Credit</option><option value="CASH">Cash</option>
          </select></label>
        </div>
        {lines.map(({ key, productId, quantity, discount }, index) => <fieldset key={key} className="procurement-line modal-fields">
          <legend>Item {index + 1}</legend>
          <label>Product<select name={`product-${key}`} required defaultValue={productId || ''}>
            <option value="">Select…</option>
            {options.products.filter(row => row.status === 'ACTIVE').map(row =>
              <option key={row.id} value={row.id}>{row.sku} · {row.name}</option>)}
          </select></label>
          <label>Quantity<input type="number" min="0.001" step="0.001" name={`quantity-${key}`} defaultValue={quantity} required /></label>
          <label>Discount (EGP)<input type="number" min="0" step="0.01" name={`discount-${key}`} defaultValue={discount ?? 0} /></label>
          {lines.length > 1 && <button type="button" className="secondary-button"
            onClick={() => setLines(current => current.filter(line => line.key !== key))}>Remove item {index + 1}</button>}
        </fieldset>)}
        <button type="button" className="secondary-button" onClick={() => {
          const key = nextLine.current++
          setLines(current => [...current, { key }])
        }}>Add item</button>
      </>}
      {!draft && order && <p className="procurement-note">{order.status} · {currency.format(order.totalAmount)}</p>}
      {detail?.belowCostWarning && <p className="procurement-note">At least one line is priced below its current stock cost.</p>}
      {action === 'view' && <ul className="procurement-items">{detail.items.map(line => <li key={line.id}>
        <strong>{options?.products.find(row => row.id === line.productId)?.name || line.productId}</strong>
        <span>{line.quantity} × {currency.format(line.unitPrice)} · discount {currency.format(line.discount)} · {currency.format(line.lineTotal)}</span>
      </li>)}</ul>}
      {action === 'history' && <ul className="procurement-items">{history.length ? history.map(receipt =>
        <li key={receipt.id}><strong>{receipt.number}</strong>
          <span>{receipt.items.map(line =>
            `${options?.products.find(product => product.id === line.productId)?.sku || line.productId} × ${line.quantity}`).join(', ')}</span>
        </li>) : <li>No stock has been issued for this order.</li>}</ul>}
      {issuing && <div className="modal-fields">{detail.items.filter(line => line.quantity > line.fulfilledQty).map(line => {
        const remaining = Math.round((line.quantity - line.fulfilledQty) * 1000) / 1000
        const name = options?.products.find(product => product.id === line.productId)?.name || line.productId
        return <label key={line.id}>{name} · {remaining} remaining
          <input name={`issue-${line.id}`} type="number" min="0.001" max={remaining} step="0.001" /></label>
      })}</div>}
      {action === 'confirm' && manager && <div className="modal-fields">
        <label>Credit exception reason<input name="creditReason" maxLength={1000} /></label>
        <label>Discount exception reason<input name="discountReason" maxLength={1000} /></label>
      </div>}
      {action === 'cancel' && <div className="modal-fields">
        <label>Cancellation reason<input name="reason" maxLength={1000} required /></label>
      </div>}
      {error && <p role="alert" className="error-text">{error}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" disabled={saving} onClick={onClose}>Close</button>
        {!viewing && <button className="primary-button" disabled={saving || (draft && !options)}>
          {saving ? 'Saving…' : draft ? 'Save draft' : titles[action]}
        </button>}
      </div>
    </form>
  </dialog>
}
