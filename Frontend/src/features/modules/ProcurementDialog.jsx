import { useEffect, useRef, useState } from 'react'
import { X } from 'lucide-react'
import { apiRequest, listAllPages } from '../../services/api'

const nextLine = () => ({ key: crypto.randomUUID() })
const receivable = order => ['APPROVED', 'PARTIALLY_RECEIVED'].includes(order.status)
const localDate = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Cairo' }).format(new Date())

export function procurementActions(moduleKey, row, roles) {
  const actions = [{ key: 'details', label: 'View' }]
  if (moduleKey === 'goods-receipts') {
    if (row.status === 'DRAFT' && roles.includes('WAREHOUSE')) actions.push({ key: 'post', label: 'Post receipt' })
    if (row.status === 'POSTED' && roles.includes('WAREHOUSE')) actions.push({ key: 'corrections', label: 'Corrections and custody' })
    return actions
  }

  const purchasing = roles.includes('PURCHASING')
  const manager = roles.includes('MANAGER')
  const corrected = row.items.some(item => Number(item.receiptTotals?.compensatedAccepted) + Number(item.receiptTotals?.compensatedRejected) > 0)
  const needsReconciliation = row.items.some(item => item.receiptTotals?.reconciliationNeeded)
  const terminal = ['RECEIVED','CLOSED'].includes(row.status)
  if (purchasing && (needsReconciliation || corrected && receivable(row) || terminal && row.items.some(item => Number(item.outstandingQuantity) > 0))) actions.push({ key: 'reconcile', label: 'Reconcile receiving' })
  if (purchasing && !corrected && ['DRAFT','APPROVED','PARTIALLY_RECEIVED'].includes(row.status)) actions.push({ key: 'allocate', label: 'Allocate receiving quantities' })
  if (manager && (receivable(row) || terminal)) actions.push({ key: 'reviewPlan', label: 'Review receiving plan' })
  if (row.status === 'DRAFT' && purchasing) {
    actions.push({ key: 'edit', label: 'Edit' }, { key: 'replacement', label: 'Link replacement' }, { key: 'submit', label: 'Submit' })
  }
  if (row.status === 'SUBMITTED' && manager) actions.push({ key: 'approve', label: 'Approve' })
  if ((purchasing || manager) && ['DRAFT', 'SUBMITTED'].includes(row.status)
      || manager && row.status === 'APPROVED') {
    actions.push({ key: 'cancel', label: 'Cancel order' })
  }
  if (manager && row.status === 'PARTIALLY_RECEIVED') {
    actions.push({ key: 'cancel', label: 'Close remaining quantity' })
  }
  return actions
}

export function ProcurementDialog({ moduleKey, action, record, onClose, onSaved }) {
  const dialog = useRef(null)
  const isReceipt = moduleKey === 'goods-receipts'
  const path = `/${moduleKey}`
  const editing = action.key === 'edit'
  const creating = action.key === 'create'
  const isForm = creating || editing
  const isDetails = action.key === 'details'
  const number = record?.receiptNumber || record?.poNumber
  const title = isDetails ? number : action.label
  const [choices, setChoices] = useState(null)
  const [orderId, setOrderId] = useState('')
  const [allocation, setAllocation] = useState(null)
  const [siteId, setSiteId] = useState('')
  useEffect(() => {
    if (!orderId) return
    let current = true
    apiRequest(`/purchase-orders/${orderId}/receiving-balances`).then(rows => {
      if (current) setAllocation({ orderId, rows })
    }).catch(cause => { if (current) setError(cause.message) })
    return () => { current = false }
  }, [orderId])
  const balances = allocation?.orderId === orderId ? allocation.rows : []
  const receiptLines = line => balances.find(row => row.warehouseId === siteId && row.lineId === line.id)
  const [lines, setLines] = useState(() => record?.items?.map(item => ({ ...item, key: item.id })) ?? [nextLine()])
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    return () => { if (element.open) element.close() }
  }, [])

  useEffect(() => {
    if (!isForm) return
    let active = true
    const requests = isReceipt
      ? [listAllPages('/purchase-orders'), apiRequest('/warehouses')]
      : [listAllPages('/suppliers'), listAllPages('/products')]
    Promise.all(requests).then(([first, second]) => {
      if (active) setChoices(isReceipt
        ? { orders: first.filter(receivable), warehouses: second.filter(warehouse => warehouse.active) }
        : {
          suppliers: first.filter(supplier => supplier.active || supplier.id === record?.supplierId),
          products: second.filter(product => product.status === 'ACTIVE'
            || record?.items.some(item => item.productId === product.id)),
        })
    }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [isForm, isReceipt, record])

  const order = choices?.orders?.find(candidate => candidate.id === orderId)
  const ready = isReceipt ? choices?.orders.length && choices.warehouses.length
    : choices?.suppliers.length && choices.products.length

  async function submit(event) {
    event.preventDefault()
    setError('')
    const fields = new FormData(event.currentTarget)
    let body
    let url = `${path}/${record?.id}/${action.key}`
    let method = 'POST'
    if (isForm) {
      const notes = fields.get('notes')?.trim() || null
      url = editing ? `${path}/${record.id}` : path
      method = editing ? 'PUT' : 'POST'
      if (isReceipt) {
        const items = order.items.flatMap(item => {
          const receivedQuantity = fields.get(`received-${item.id}`)
          if (!receivedQuantity) return []
          return [{
            purchaseOrderItemId: item.id,
            receivedQuantity,
            acceptedQuantity: fields.get(`accepted-${item.id}`) || receivedQuantity,
            rejectionLocation: fields.get(`location-${item.id}`) || null,
            rejectionEvidence: fields.get(`evidence-${item.id}`) || null,
          }]
        })
        if (!items.length) { setError('Enter a received quantity for at least one item.'); return }
        if (items.some(item => Number(item.acceptedQuantity) > Number(item.receivedQuantity))) {
          setError('Accepted quantity cannot exceed received quantity.')
          return
        }
        if (items.some(item => Number(item.acceptedQuantity) < Number(item.receivedQuantity) && (!item.rejectionLocation?.trim() || !item.rejectionEvidence?.trim()))) {
          setError('Record the location and evidence for rejected goods.'); return
        }
        body = { purchaseOrderId: orderId, warehouseId: fields.get('warehouseId'), receivedDate: fields.get('receivedDate'), notes, items }
      } else {
        const items = lines.map(line => ({
          productId: fields.get(`product-${line.key}`),
          quantity: fields.get(`quantity-${line.key}`),
          unitCost: fields.get(`cost-${line.key}`),
        }))
        if (new Set(items.map(item => item.productId)).size !== items.length) {
          setError('Select a different product for each line.')
          return
        }
        body = {
          supplierId: fields.get('supplierId'), orderDate: fields.get('orderDate'),
          expectedDeliveryDate: fields.get('expectedDeliveryDate') || null, notes, items,
        }
      }
    }
    setSaving(true)
    try {
      const result = await apiRequest(url, { method, body: body ? JSON.stringify(body) : undefined })
      onSaved(`${result.receiptNumber || result.poNumber} · ${result.status.replaceAll('_', ' ').toLowerCase()}`)
    } catch (cause) {
      setError(cause.message)
    } finally {
      setSaving(false)
    }
  }

  return <dialog
    ref={dialog}
    className="modal procurement-dialog"
    aria-labelledby="procurement-dialog-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}
  >
    <form onSubmit={submit}>
      <div className="modal-head">
        <h2 id="procurement-dialog-title">{title}</h2>
        <button type="button" className="icon-button" aria-label="Close dialog" onClick={onClose} disabled={saving}><X /></button>
      </div>
      {isDetails && <>
        <p className="procurement-note">{record.status.replaceAll('_', ' ')} · {record.receivedDate || record.orderDate}</p>
        {record.notes && <p className="procurement-note">{record.notes}</p>}
        <ul className="procurement-items">
          {record.items.map(item => <li key={item.id}>
            <strong>{item.productName} ({item.sku})</strong>
            <span>{isReceipt ? `${item.receivedQuantity} received · ${item.acceptedQuantity} accepted`
              : `${item.quantity} ordered · ${item.unitCost} unit cost`}</span>
            {isReceipt && <small>Receipt line <code>{item.id}</code></small>}
            {item.receiptTotals && <span>
              Gross {item.receiptTotals.grossPhysical} physical, {item.receiptTotals.grossAccepted} accepted, {item.receiptTotals.grossRejected} rejected ?
              Corrected {item.receiptTotals.compensatedAccepted} accepted, {item.receiptTotals.compensatedRejected} rejected ?
              Net {item.receiptTotals.netPhysical} physical, {item.receiptTotals.netAccepted} accepted ?
              Receiving authority {item.receiptTotals.receivingAuthority}
              {item.receiptTotals.commercialOutstanding != null && <> ? Commercial outstanding {item.receiptTotals.commercialOutstanding} ? Free replacement coverage {item.receiptTotals.freeReplacementCoverage} ? Paid replacement {item.receiptTotals.paidReplacementQuantity}</>}
            </span>}
          </li>)}
        </ul>
      </>}
      {!isForm && !isDetails && <p className="procurement-note">
        {action.key === 'post' ? `Post ${number} and add the accepted quantities to inventory?`
          : `${action.label} for ${number}?`}
      </p>}
      {isForm && !choices && !error && <p className="procurement-note" role="status">Loading form options…</p>}
      {isForm && choices && !ready && <p className="procurement-note">
        {isReceipt ? 'A receivable purchase order and an active warehouse are required.'
          : 'An active supplier and an active product are required.'}
      </p>}
      {isForm && Boolean(ready) && <>
        <div className="modal-fields">
          {isReceipt ? <>
            <label>Purchase order<select value={orderId} onChange={event => { setOrderId(event.target.value); setSiteId('') }} required>
              <option value="">Select…</option>
              {choices.orders.map(item => <option key={item.id} value={item.id}>{item.poNumber} · {item.supplierName}</option>)}
            </select></label>
            <label>Warehouse<select name="warehouseId" value={siteId} onChange={event => setSiteId(event.target.value)} required>
              <option value="">Select…</option>
              {choices.warehouses.filter(w => balances.some(b => b.warehouseId === w.id)).map(warehouse => <option key={warehouse.id} value={warehouse.id}>{warehouse.code} · {warehouse.name}</option>)}
            </select></label>
            <label>Received date<input type="date" name="receivedDate" defaultValue={localDate()} min={order?.orderDate} required /></label>
          </> : <>
            <label>Supplier<select name="supplierId" defaultValue={record?.supplierId || ''} required>
              <option value="">Select…</option>
              {choices.suppliers.map(supplier => <option key={supplier.id} value={supplier.id}>{supplier.name}</option>)}
            </select></label>
            <label>Order date<input type="date" name="orderDate" defaultValue={record?.orderDate || localDate()} required /></label>
            <label>Expected delivery<input type="date" name="expectedDeliveryDate" defaultValue={record?.expectedDeliveryDate || ''} /></label>
          </>}
          <label>Notes<input name="notes" maxLength={1000} defaultValue={record?.notes || ''} /></label>
        </div>
        {isReceipt ? order?.items.filter(receiptLines).map(item => <fieldset className="procurement-line modal-fields" key={item.id}>
          <legend>{item.productName} ({item.sku}) · {receiptLines(item).remaining} available to receive</legend>
          <label>Received quantity<input name={`received-${item.id}`} type="number" min="0.001" max={receiptLines(item).remaining} step="0.001" /></label>
          <label>Accepted quantity<input name={`accepted-${item.id}`} type="number" min="0" max={receiptLines(item).remaining} step="0.001" placeholder="All received" /></label>
          <label>Rejected goods location<input name={`location-${item.id}`} maxLength={240} /></label>
          <label>Inspection or rejection evidence<input name={`evidence-${item.id}`} maxLength={500} /></label>
        </fieldset>) : <>
          {lines.map((line, index) => <fieldset className="procurement-line modal-fields" key={line.key}>
            <legend>Item {index + 1}</legend>
            <label>Product<select name={`product-${line.key}`} defaultValue={line.productId || ''} required>
              <option value="">Select…</option>
              {choices.products.map(product => <option key={product.id} value={product.id}>{product.sku} · {product.name}</option>)}
            </select></label>
            <label>Quantity<input name={`quantity-${line.key}`} type="number" min="0.001" step="0.001" defaultValue={line.quantity} required /></label>
            <label>Unit cost<input name={`cost-${line.key}`} type="number" min="0" step="0.0001" defaultValue={line.unitCost} required /></label>
            {lines.length > 1 && <button type="button" className="secondary-button" onClick={() => setLines(current => current.filter(item => item.key !== line.key))}>Remove item {index + 1}</button>}
          </fieldset>)}
          <button type="button" className="secondary-button" onClick={() => setLines(current => [...current, nextLine()])}>Add item</button>
        </>}
      </>}
      {error && <p className="error-text" role="alert">{error}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" onClick={onClose} disabled={saving}>{isDetails ? 'Close' : 'Back'}</button>
        {!isDetails && <button className="primary-button" disabled={saving || (isForm && (!ready || (isReceipt && (!order || !siteId))))}>
          {saving ? 'Saving…' : isForm ? 'Save draft' : action.label}
        </button>}
      </div>
    </form>
  </dialog>
}
