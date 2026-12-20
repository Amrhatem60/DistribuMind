import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { X } from 'lucide-react'
import { apiRequest, listAllPages } from '../../services/api'
import { ReplenishmentPanel } from '../optimization/ReplenishmentPanel'
import { SearchableSelect } from '../../components/SearchableSelect'

const nextLine = () => ({ key: crypto.randomUUID() })
const receivable = order => ['APPROVED', 'PARTIALLY_RECEIVED'].includes(order.status)
const localDate = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Cairo' }).format(new Date())

export function procurementActions(moduleKey, row, roles) {
  const actions = [{ key: 'details', label: 'View' }]
  if (moduleKey === 'goods-receipts') {
    if (row.status === 'DRAFT' && roles.some(role=>['WAREHOUSE','SUPER_ADMIN'].includes(role))) actions.push({ key: 'post', label: 'Post receipt' })
    if (row.status === 'POSTED' && roles.some(role=>['WAREHOUSE','SUPER_ADMIN'].includes(role))) actions.push({ key: 'corrections', label: 'Corrections and custody' })
    return actions
  }

  const purchasing = roles.some(role=>['PURCHASING','SUPER_ADMIN'].includes(role))
  const manager = roles.some(role=>['MANAGER','SUPER_ADMIN'].includes(role))
  const corrected = row.items.some(item => Number(item.receiptTotals?.compensatedAccepted) + Number(item.receiptTotals?.compensatedRejected) > 0)
  const needsReconciliation = row.items.some(item => item.receiptTotals?.reconciliationNeeded)
  const terminal = ['RECEIVED','CLOSED'].includes(row.status)
  if (purchasing && (needsReconciliation || corrected && receivable(row) || terminal && row.items.some(item => Number(item.outstandingQuantity) > 0))) actions.push({ key: 'reconcile', label: 'Reconcile receiving' })
  if (purchasing && !corrected && ['DRAFT','APPROVED','PARTIALLY_RECEIVED'].includes(row.status)) actions.push({ key: 'allocate', label: 'Allocate receiving quantities' })
  if (manager && (receivable(row) || terminal)) actions.push({ key: 'reviewPlan', label: 'Review receiving plan' })
  if (row.status === 'DRAFT' && purchasing) {
    actions.push({ key: 'edit', label: 'Edit' }, { key: 'submit', label: 'Submit' })
    if (purchasing) actions.push({ key: 'replacement', label: 'Link replacement' })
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
  const {t:tr,error:localError,money,date,number:displayNumber,status:localStatus}=useI18n('operations')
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
      : [listAllPages('/suppliers'), listAllPages('/products'),apiRequest('/units')]
    Promise.all(requests).then(([first, second, units]) => {
      if (active) setChoices(isReceipt
        ? { orders: first.filter(receivable), warehouses: second.filter(warehouse => warehouse.active) }
        : {
          suppliers: first.filter(supplier => supplier.active || supplier.id === record?.supplierId),
          products: second.filter(product => product.status === 'ACTIVE'
            || record?.items.some(item => item.productId === product.id)),
          units,
        })
    }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [isForm, isReceipt, record])

  const order = choices?.orders?.find(candidate => candidate.id === orderId)
  const ready = isReceipt ? choices?.orders.length && choices.warehouses.length
    : choices?.suppliers.length && choices.products.length
  const editLine=(key,patch)=>setLines(current=>current.map(line=>line.key===key?{...line,...patch}:line))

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
        <h2 id="procurement-dialog-title">{isDetails?<bdi>{title}</bdi>:tr(title)}</h2>
        <button type="button" className="icon-button" aria-label={tr("Close dialog")} onClick={onClose} disabled={saving}><X /></button>
      </div>
      {isDetails && <>
        <dl className="phase-e-po-summary">
          <div><dt>{tr("Status")}</dt><dd>{localStatus(record.status)}</dd></div>
          <div><dt>{isReceipt ? tr("Received on") : tr("Ordered on")}</dt><dd>{date(record.receivedDate || record.orderDate)}</dd></div>
          {!isReceipt && <>
            <div><dt>{tr("Supplier")}</dt><dd>{record.supplierName || '—'}</dd></div>
            <div><dt>{tr("Expected delivery")}</dt><dd>{record.expectedDeliveryDate ? date(record.expectedDeliveryDate) : tr("Not recorded")}</dd></div>
            <div><dt>{tr("Subtotal")}</dt><dd>{money(record.subtotal)}</dd></div>
          </>}
        </dl>
        <p className="procurement-note">{tr(isReceipt?(record.status==='DRAFT'?'Draft receipt: verify received and accepted quantities before posting.':'Posted receipt: review recorded quantities and use the authorized correction workflow if needed.'):(record.status==='DRAFT'?'Draft order: review quantities and supplier details before submission.':record.status==='SUBMITTED'?'Submitted order: independent approval is required before receiving.':['APPROVED','PARTIALLY_RECEIVED'].includes(record.status)?'Approved purchase: receive quantities within the authorized warehouse allocation.':'Review recorded receipt progress and remaining commitments.'))}</p>
        {record.notes && <p className="procurement-note">{record.notes}</p>}
        <ul className="procurement-items">
          {record.items.map(item => <li key={item.id}>
            <strong>{item.productName} ({item.sku})</strong>
            {isReceipt ? <>
              <span>{displayNumber(item.receivedQuantity)}{" "+tr("received ·")+" "}{displayNumber(item.acceptedQuantity)}{" "+tr("accepted")}</span>
              <small>{tr("Receipt line")+" "}<code>{item.id}</code></small>
            </> : <dl className="phase-e-po-summary">
              <div><dt>{tr("Ordered")}</dt><dd>{item.quantity}</dd></div>
              <div><dt>{tr("Outstanding")}</dt><dd>{item.outstandingQuantity ?? tr("Unavailable")}</dd></div>
              <div><dt>{tr("Unit cost")}</dt><dd>{money(item.unitCost)}</dd></div>
              <div><dt>{tr("Line subtotal")}</dt><dd>{money(item.lineTotal)}</dd></div>
            </dl>}
            {item.receiptTotals && <>
              <span>{tr("Net accepted")+" "}{item.receiptTotals.netAccepted}{" "+tr("· Receiving authority")+" "}{item.receiptTotals.receivingAuthority}</span>
              <details>
                <summary>{tr("Receipt corrections and replacement coverage")}</summary>
                <dl className="phase-e-po-summary">
                  {[
                    ['Gross physical', item.receiptTotals.grossPhysical],
                    ['Gross accepted', item.receiptTotals.grossAccepted],
                    ['Gross rejected', item.receiptTotals.grossRejected],
                    ['Corrected accepted', item.receiptTotals.compensatedAccepted],
                    ['Corrected rejected', item.receiptTotals.compensatedRejected],
                    ['Net physical', item.receiptTotals.netPhysical],
                    ['Commercial outstanding', item.receiptTotals.commercialOutstanding],
                    ['Free replacement coverage', item.receiptTotals.freeReplacementCoverage],
                    ['Paid replacement', item.receiptTotals.paidReplacementQuantity],
                  ].filter(([,value])=>value!=null).map(([label,value])=><div key={label}><dt>{tr(label)}</dt><dd>{value}</dd></div>)}
                </dl>
              </details>
            </>}
          </li>)}
        </ul>
      </>}
      {!isForm && !isDetails && <p className="procurement-note">
        {action.key === 'post' ? tr('Post {number} and add the accepted quantities to inventory?',{number})
          : tr('{action} for {number}?',{action:tr(action.label),number})}
      </p>}
      {isForm && !choices && !error && <p className="procurement-note" role="status">{tr("Loading form options…")}</p>}
      {isForm && choices && !ready && <p className="procurement-note">
        {isReceipt ? tr("A receivable purchase order and an active warehouse are required.")
          : tr("An active supplier and an active product are required.")}
      </p>}
      {isForm && Boolean(ready) && <>
        <div className="modal-fields">
          {isReceipt ? <>
            <SearchableSelect label={tr('Purchase order')} options={choices.orders.map(item=>({value:item.id,label:`${item.poNumber} · ${item.supplierName}`}))} value={orderId} onChange={event=>{setOrderId(event.target.value);setSiteId('')}} required/>
            <label>{tr("Warehouse")}<select name="warehouseId" value={siteId} onChange={event => setSiteId(event.target.value)} required>
              <option value="">{tr("Select…")}</option>
              {choices.warehouses.filter(w => balances.some(b => b.warehouseId === w.id)).map(warehouse => <option key={warehouse.id} value={warehouse.id}>{warehouse.code} · {warehouse.name}</option>)}
            </select></label>
            <label>{tr("Received date")}<input type="date" name="receivedDate" defaultValue={localDate()} min={order?.orderDate} required /></label>
          </> : <>
            <SearchableSelect label={tr('Supplier')} name="supplierId" options={choices.suppliers.map(supplier=>({value:supplier.id,label:supplier.name}))} defaultValue={record?.supplierId||''} required/>
            <label>{tr("Order date")}<input type="date" name="orderDate" defaultValue={record?.orderDate || localDate()} required /></label>
            <label>{tr("Expected delivery")}<input type="date" name="expectedDeliveryDate" defaultValue={record?.expectedDeliveryDate || ''} /></label>
          </>}
          <label>{tr("Notes")}<input name="notes" maxLength={1000} defaultValue={record?.notes || ''} /></label>
        </div>
        {isReceipt ? order?.items.filter(receiptLines).map(item => <fieldset className="procurement-line modal-fields" key={item.id}>
          <legend>{item.productName} ({item.sku}) · {receiptLines(item).remaining}{" "+tr("available to receive")}</legend>
          <label>{tr("Received quantity")}<input name={`received-${item.id}`} type="number" min="0.001" max={receiptLines(item).remaining} step="0.001" /></label>
          <label>{tr("Accepted quantity")}<input name={`accepted-${item.id}`} type="number" min="0" max={receiptLines(item).remaining} step="0.001" placeholder={tr("All received")} /></label>
          <label>{tr("Rejected goods location")}<input name={`location-${item.id}`} maxLength={240} /></label>
          <label>{tr("Inspection or rejection evidence")}<input name={`evidence-${item.id}`} maxLength={500} /></label>
        </fieldset>) : <>
          {lines.map((line, index) => <fieldset className="procurement-line modal-fields" key={line.key}>
            <legend>{tr("Item")+" "}{index + 1}</legend>
            <SearchableSelect label={tr('Product')} name={`product-${line.key}`} value={line.productId||''} required options={choices.products.map(product=>({value:product.id,label:`${product.sku} · ${product.name}`}))}
              onChange={event=>editLine(line.key,{productId:event.target.value,adviceProduct:null,...(line.adviceProduct?{quantity:''}:{})})}/>
            <label>{tr("Quantity")}<input name={`quantity-${line.key}`} type="number" min="0.001" step="0.001" value={line.quantity??''}
              onChange={event=>editLine(line.key,{quantity:event.target.value,adviceProduct:null})} required /></label>
            <label>{tr("Unit cost")}<input name={`cost-${line.key}`} type="number" min="0" step="0.0001" defaultValue={line.unitCost} required /></label>
            {line.productId&&<ReplenishmentPanel key={line.productId} productId={line.productId}
              allowsDecimal={choices.units?.find(unit=>unit.id===choices.products.find(p=>p.id===line.productId)?.unitId)?.allowsDecimal===true}
              onApply={quantity=>editLine(line.key,{quantity,adviceProduct:line.productId})}/>}
            {lines.length > 1 && <button type="button" className="secondary-button" onClick={() => setLines(current => current.filter(item => item.key !== line.key))}>{tr("Remove item")+" "}{index + 1}</button>}
          </fieldset>)}
          <button type="button" className="secondary-button" onClick={() => setLines(current => [...current, nextLine()])}>{tr("Add item")}</button>
        </>}
      </>}
      {error && <p className="error-text" role="alert">{localError(error)}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" onClick={onClose} disabled={saving}>{isDetails ? tr("Close") : tr("Back")}</button>
        {!isDetails && <button className="primary-button" disabled={saving || (isForm && (!ready || (isReceipt && (!order || !siteId))))}>
          {saving ? tr("Saving…") : isForm ? tr("Save draft") : tr(action.label)}
        </button>}
      </div>
    </form>
  </dialog>
}
