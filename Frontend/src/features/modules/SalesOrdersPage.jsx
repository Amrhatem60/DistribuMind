import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { Link, useOutletContext } from 'react-router-dom'
import { apiRequest, listAllPages } from '../../services/api'

const titles = { new: 'New sales order', edit: 'Edit draft', view: 'Sales order', confirm: 'Confirm order',
  cancel: 'Cancel order', fulfil: 'Record pick', history: 'Shipments', 'close-remainder': 'Close unshipped remainder',
  creditRequest: 'Request credit exception', creditApproval: 'Review credit exception' }

export function SalesOrdersPage({ fulfilmentMode = false }) {
  const {t:tr,error:localError,money,date,status:localStatus}=useI18n('operations')
  const roles = useOutletContext()?.roles || []
  const manager = roles.some(role => ['MANAGER','SUPER_ADMIN'].includes(role))
  const finance = roles.some(role => ['FINANCE','SUPER_ADMIN'].includes(role))
  const canWrite = !fulfilmentMode && (manager || roles.includes('SALES_REP'))
  const canFulfil = fulfilmentMode && roles.some(role=>['WAREHOUSE','SUPER_ADMIN'].includes(role))
  const canRead = manager || roles.some(role => ['WAREHOUSE', 'FINANCE', 'DELIVERY_COORDINATOR', 'SALES_REP', 'SUPER_ADMIN'].includes(role))
  const needsCustomers = manager || roles.includes('SALES_REP') || roles.some(role=>['FINANCE','SUPER_ADMIN'].includes(role))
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
    Promise.all([listAllPages('/products'), apiRequest(needsCustomers ? '/warehouses/operational-options' : '/warehouses'), needsCustomers ? listAllPages('/customers') : [], manager?apiRequest('/units'):[]])
      .then(([products, warehouses, customers, units]) => {
        if (active) setOptions({ products, warehouses, customers, units })
      }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [canRead, needsCustomers, manager])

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
      const cash = detail?.order.paymentType === 'CASH'
      const [requests, payments, shipments] = await Promise.all([
        (action === 'creditApproval' || (action === 'confirm' && !cash))
          ? apiRequest(`/sales-orders/${id}/credit-exceptions`) : [],
        action === 'confirm' && cash ? apiRequest(`/sales-orders/${id}/prepayments`) : [],
        action === 'history' ? apiRequest(`/sales-orders/${id}/shipments`) : [],
      ])
      setOperation({ action, detail, history, requests, payments, shipments })
    } catch (cause) { setError(cause.message) }
    finally { setOpening(false) }
  }

  return <div className="page-enter">
    <div className="page-heading">
      <div><h1>{fulfilmentMode ? tr("Fulfilment") : tr("Sales Orders")}</h1>
        <p>{fulfilmentMode ? tr("Pick and pack reserved stock. Dispatch the assigned delivery plan to post the stock issue.") : tr("Price orders, review stock and credit, and confirm customer commitments.")}</p></div>
      {canWrite && <button className="primary-button" onClick={() => open('new')} disabled={opening}>{tr("New sales order")}</button>}
      {roles.includes('MANAGER')&&<Link className="secondary-button" to="/operations-research?resource=capacity">{tr("Product mix recommendation")}</Link>}
    </div>
    {canRead ? <section className="panel module-panel">
      {error && <p role="alert" className="module-error">{localError(error)}</p>}
      {notice && <p role="status" className="procurement-success">{localError(notice)}</p>}
      <div className="table-scroll"><table className="data-table">
        <thead><tr>{['Order', 'Customer', 'Order date', 'Payment', 'Total', 'Status', 'Actions'].map(label =>
          <th scope="col" key={label}>{tr(label)}</th>)}</tr></thead>
        <tbody>{records?.length ? records.map(row => <tr key={row.id}>
          <td>{row.orderNumber}</td><td>{options?.customers.find(customer => customer.id === row.customerId)?.name || row.customerId}</td>
          <td>{date(row.orderDate)}</td><td>{localStatus(row.paymentType)}</td><td>{money(row.totalAmount)}</td>
          <td>{localStatus(row.status)}</td>
          <td><div className="toolbar-actions">
            <button className="secondary-button small-button" onClick={() => open(fulfilmentMode ? 'history' : 'view', row.id)} disabled={opening}>
              {fulfilmentMode ? tr("Shipments") : tr("View")}</button>
            {canFulfil && ['CONFIRMED', 'PARTIALLY_FULFILLED'].includes(row.status) &&
              <button className="secondary-button small-button" onClick={() => open('fulfil', row.id)} disabled={opening}>{tr("Record pick")}</button>}
            {canWrite && row.status === 'DRAFT' && <>
              <button className="secondary-button small-button" onClick={() => open('edit', row.id)} disabled={opening}>{tr("Edit draft")}</button>
              <button className="secondary-button small-button" onClick={() => open('confirm', row.id)} disabled={opening}>{tr("Confirm")}</button>
              {row.paymentType === 'CREDIT' &&
                <button className="secondary-button small-button" onClick={() => open('creditRequest', row.id)} disabled={opening}>{tr("Request credit exception")+" "}</button>}
            </>}
            {!fulfilmentMode && finance && row.status === 'DRAFT' && row.paymentType === 'CREDIT' &&
              <button className="secondary-button small-button" onClick={() => open('creditApproval', row.id)} disabled={opening}>{tr("Review credit exception")+" "}</button>}
            {canWrite && ['DRAFT', 'CONFIRMED'].includes(row.status) &&
              <button className="secondary-button small-button" onClick={() => open('cancel', row.id)} disabled={opening}>{tr("Cancel order")}</button>}
            {canWrite && row.status === 'PARTIALLY_FULFILLED' &&
              <button className="secondary-button small-button" onClick={() => open('close-remainder', row.id)} disabled={opening}>{tr("Close remainder")}</button>}
          </div></td>
        </tr>) : <tr><td className="empty-cell" colSpan={7}>
          {error ? tr("Unable to load sales orders.") : records ? tr("No sales orders found.") : tr("Loading sales orders…")}
        </td></tr>}</tbody>
      </table></div>
      <div className="table-footer">
        <span>{tr("Page")+" "}{page + 1}</span>
        <div><button disabled={!records || page === 0} onClick={() => setPage(value => value - 1)}>{tr("Previous")}</button>
          <button disabled={records?.length !== 20} onClick={() => setPage(value => value + 1)}>{tr("Next")}</button></div>
      </div>
    </section> : <p role="status">{tr("Your role does not have access to sales orders.")}</p>}
    {operation && <SalesOrderDialog {...operation} options={options} canFulfil={canFulfil}
      onClose={() => setOperation(null)} onSaved={order => {
        setOperation(null)
        setNotice(typeof order === 'string' ? order : `${order.orderNumber || order.number} · ${order.status.toLowerCase()}`)
        setPage(0)
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function SalesOrderDialog({ action, detail, history, requests, payments, shipments, options, canFulfil, onClose, onSaved }) {
  const {t:tr,error:localError,money,date,status:localStatus}=useI18n('operations')
  const manager=useOutletContext()?.roles?.some(role => ['MANAGER','SUPER_ADMIN'].includes(role))
  const dialog = useRef(null)
  const order = detail?.order
  function reservedPlanning(line) {
    const unit=options?.units?.find(unit=>unit.id===options.products.find(p=>p.id===line.productId)?.unitId)
    const warehouse=options?.warehouses?.find(site=>site.id===order?.warehouseId)
    const quantity=Math.round(Math.min(line.reservedQty,line.quantity-line.fulfilledQty)*1000)/1000
    if(!manager||!['CONFIRMED','PARTIALLY_FULFILLED'].includes(order?.status)||!(quantity>0)||!unit||!warehouse)return null
    return <Link to="/operations-research?type=TRANSPORTATION" state={{reservedDecision:{
      quantity,unit:unit.code,integer:!unit.allowsDecimal,source:warehouse.name.slice(0,80),
      label:'Reserved quantity for '+order.orderNumber+' · '+(options.products.find(p=>p.id===line.productId)?.sku||'product')
    }}}>{tr("Plan reserved order shipment")}</Link>
  }
  const draft = action === 'new' || action === 'edit'
  const viewing = action === 'view' || action === 'history'
  const issuing = action === 'fulfil'
  const issueKey = useRef(null)
  const confirmCommand = useRef(null)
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
    let endpoint = draft ? path : `${path}/${action}`
    let body = draft ? {
      customerId: fields.get('customerId'), warehouseId: fields.get('warehouseId'),
      orderDate: fields.get('orderDate'), requiredDate: fields.get('requiredDate') || null,
      paymentType: fields.get('paymentType'),
      items: lines.map(({ key }) => ({
        productId: fields.get(`product-${key}`), quantity: fields.get(`quantity-${key}`),
        discount: fields.get(`discount-${key}`) || null,
      })),
    } : Object.fromEntries(fields)
    if (action === 'confirm') {
      const material = {
        paymentId: fields.get('paymentId') || null,
        creditExceptionId: fields.get('creditExceptionId') || null,
        expectedVersion: order.version,
      }
      const fingerprint = JSON.stringify(material)
      if (confirmCommand.current?.fingerprint !== fingerprint) {
        confirmCommand.current = { fingerprint, id: crypto.randomUUID() }
      }
      body = { ...material, commandId: confirmCommand.current.id }
    }
    if (action === 'creditRequest') endpoint = `${path}/credit-exceptions`
    if (action === 'creditApproval') {
      endpoint = `${path}/credit-exceptions/${fields.get('requestId')}/approve`
      body = {}
    }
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
      endpoint = `${path}/shipments`
      body = { items, expectedVersion: order.version, shortageReason: fields.get('shortageReason') || null }
    }
    try {
      const response = await apiRequest(endpoint, {
        method: action === 'edit' ? 'PATCH' : 'POST', body: JSON.stringify(body),
        headers: issuing ? { 'Idempotency-Key': issueKey.current } : undefined,
      })
      if (action === 'creditRequest') onSaved('Credit exception sent to Finance.')
      else if (action === 'creditApproval') onSaved('Credit exception approved.')
      else if (issuing) onSaved('Pick recorded. Open Shipments to pack it.')
      else onSaved(response.order || response)
    } catch (cause) { setError(cause.message) }
    finally { setSaving(false) }
  }

  async function updateShipment(shipmentId, operation) {
    setSaving(true)
    setError('')
    try {
      await apiRequest(`/sales-orders/${order.id}/shipments/${shipmentId}/${operation}`, { method: 'POST' })
      onSaved(operation === 'pack' ? 'Shipment packed and ready for delivery planning.' : 'Unshipped work cancelled.')
    } catch (cause) { setError(cause.message) }
    finally { setSaving(false) }
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="sales-order-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={submit}>
      <div className="modal-head"><h2 id="sales-order-title">{tr(titles[action])}{order && ` · ${order.orderNumber}`}</h2></div>
      {draft && !options && <p role="status" className="procurement-note">{tr("Loading form choices…")}</p>}
      {draft && options && <>
        <div className="modal-fields">
          <label>{tr("Customer")}<select name="customerId" required defaultValue={order?.customerId || ''}>
            <option value="">{tr("Select…")}</option>
            {options.customers.filter(row => row.active).map(row => <option key={row.id} value={row.id}>{row.name}</option>)}
          </select></label>
          <label>{tr("Warehouse")}<select name="warehouseId" required defaultValue={order?.warehouseId || ''}>
            <option value="">{tr("Select…")}</option>
            {options.warehouses.map(row => <option key={row.id} value={row.id}>{row.name}</option>)}
          </select></label>
          <label>{tr("Order date")}<input name="orderDate" type="date" defaultValue={order?.orderDate || today} required /></label>
          <label>{tr("Required date")}<input name="requiredDate" type="date" defaultValue={order?.requiredDate || ''} /></label>
          <label>{tr("Payment type")}<select name="paymentType" defaultValue={order?.paymentType || 'CREDIT'}>
            <option value="CREDIT">{tr("Credit")}</option><option value="CASH">{tr("Cash")}</option>
          </select></label>
        </div>
        {lines.map(({ key, productId, quantity, discount }, index) => <fieldset key={key} className="procurement-line modal-fields">
          <legend>{tr("Item")+" "}{index + 1}</legend>
          <label>{tr("Product")}<select name={`product-${key}`} required defaultValue={productId || ''}>
            <option value="">{tr("Select…")}</option>
            {options.products.filter(row => row.status === 'ACTIVE').map(row =>
              <option key={row.id} value={row.id}>{row.sku} · {row.name}</option>)}
          </select></label>
          <label>{tr("Quantity")}<input type="number" min="0.001" step="0.001" name={`quantity-${key}`} defaultValue={quantity} required /></label>
          <label>{tr("Discount (EGP)")}<input type="number" min="0" step="0.01" name={`discount-${key}`} defaultValue={discount ?? 0} /></label>
          {lines.length > 1 && <button type="button" className="secondary-button"
            onClick={() => setLines(current => current.filter(line => line.key !== key))}>{tr("Remove item")+" "}{index + 1}</button>}
        </fieldset>)}
        <button type="button" className="secondary-button" onClick={() => {
          const key = nextLine.current++
          setLines(current => [...current, { key }])
        }}>{tr("Add item")}</button>
      </>}
      {!draft && order && <p className="procurement-note">{localStatus(order.status)} · {money(order.totalAmount)}</p>}
      {detail?.belowCostWarning && <p className="procurement-note">{tr("At least one line is priced below its current stock cost.")}</p>}
      {action === 'view' && <ul className="procurement-items">{detail.items.map(line => <li key={line.id}>
        <strong>{options?.products.find(row => row.id === line.productId)?.name || line.productId}</strong>
        <span>{line.quantity} × {money(line.unitPrice)}{" "+tr("· discount")+" "}{money(line.discount)} · {money(line.lineTotal)}</span>
        {reservedPlanning(line)}
        {manager&&['CONFIRMED','PARTIALLY_FULFILLED'].includes(order.status)&&line.quantity-line.fulfilledQty-line.reservedQty>0&&
          <Link to={'/operations-research?type=TRANSPORTATION&productId='+encodeURIComponent(line.productId)}
            state={{demand:{quantity:Math.round((line.quantity-line.fulfilledQty-line.reservedQty)*1000)/1000,
              label:'Unreserved outstanding order '+order.orderNumber}}}>{tr("Plan unreserved order allocation")}</Link>}
      </li>)}</ul>}
      {action === 'history' && <ul className="procurement-items">{shipments.map(shipment =>
        <li key={shipment.id}>
          <strong>{shipment.status === 'FAILED_HELD' ? tr("Failed delivery · custody held") : localStatus(shipment.status)}</strong>
          <span>{shipment.lines.map(line =>
            `${options?.products.find(product => product.id === line.productId)?.sku || line.productId} × ${line.quantity}`).join(', ')}
          </span>
          {shipment.shortageReason && <span>{shipment.shortageReason}</span>}
          {canFulfil && shipment.status === 'PICKED' && <button type="button" className="secondary-button"
            disabled={saving} onClick={() => updateShipment(shipment.id, 'pack')}>{tr("Confirm packed")}</button>}
          {canFulfil && ['PICKED', 'PACKED'].includes(shipment.status) && <button type="button" className="secondary-button"
            disabled={saving} onClick={() => updateShipment(shipment.id, 'cancel')}>{tr("Cancel unshipped work")}</button>}
        </li>)}</ul>}
      {action === 'history' && <ul className="procurement-items">{history.length ? history.map(receipt =>
        <li key={receipt.id}><strong>{receipt.number}</strong>
          <span>{receipt.items.map(line =>
            `${options?.products.find(product => product.id === line.productId)?.sku || line.productId} × ${line.quantity}`).join(', ')}</span>
        </li>) : <li>{tr("No stock has been issued for this order.")}</li>}</ul>}
      {issuing && <div className="modal-fields">{detail.items.filter(line => line.quantity > line.fulfilledQty).map(line => {
        const remaining = Math.round((line.quantity - line.fulfilledQty) * 1000) / 1000
        const name = options?.products.find(product => product.id === line.productId)?.name || line.productId
        return <label key={line.id}>{name} · {remaining}{" "+tr("remaining")+" "}<input name={`issue-${line.id}`} type="number" min="0.001" max={remaining} step="0.001" /></label>
      })}</div>}
      {action === 'confirm' && <div className="modal-fields">
        {order.paymentType === 'CASH' && order.totalAmount > 0 && <label>{tr("Verified customer payment")+" "}<select name="paymentId" required>
            <option value="">{tr("Select available funds")}</option>
            {payments.filter(payment => Number(payment.available) >= Number(order.totalAmount)).map(payment =>
              <option key={payment.id} value={payment.id}>{payment.number} · {money(payment.available)}</option>)}
          </select>
        </label>}
        {order.paymentType === 'CREDIT' && requests.some(item => item.approved) && <label>{tr("Approved exception")+" "}<select name="creditExceptionId">
            <option value="">{tr("Use ordinary credit terms")}</option>
            {requests.filter(item => item.approved).map(({ request }) =>
              <option key={request.id} value={request.id}>{money(request.projectedExposure)} · {request.reason}</option>)}
          </select>
        </label>}
      </div>}
      {action === 'creditRequest' && <div className="modal-fields">
        <label>{tr("Business reason")}<input name="reason" maxLength={1000} required /></label>
      </div>}
      {action === 'creditApproval' && <div className="modal-fields">
        {requests.some(item => !item.approved) ? <>
          <label>{tr("Pending exception")}<select name="requestId" required>
            <option value="">{tr("Select an exception")}</option>
            {requests.filter(item => !item.approved).map(({ request }) =>
              <option key={request.id} value={request.id}>{money(request.projectedExposure)} · {request.reason}</option>)}
          </select></label>
          <ul className="procurement-items">{requests.filter(item => !item.approved).map(({ request }) =>
            <li key={request.id}><strong>{request.reason}</strong>
              <span>{tr("Order")+" "}{money(request.commercialAmount)}{" "+tr("· excess")+" "}{money(request.excess)}{" "+tr("· expires")+" "}{date(request.expiresAt,{dateStyle:'medium',timeStyle:'short'})}</span>
            </li>)}</ul>
        </> : <p role="status">{tr("No pending credit exceptions for this revision.")}</p>}
      </div>}
      {issuing && <div className="modal-fields"><label>{tr("Partial pick reason")}<input name="shortageReason" maxLength={1000} /></label></div>}
      {['cancel', 'close-remainder'].includes(action) && <div className="modal-fields">
        <label>{action === 'cancel' ? tr("Cancellation reason") : tr("Closure reason and customer agreement")}
          <input name="reason" maxLength={1000} required /></label>
      </div>}
      {error && <p role="alert" className="error-text">{localError(error)}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" disabled={saving} onClick={onClose}>{tr("Close")}</button>
        {!viewing && <button className="primary-button"
          disabled={saving || (draft && !options) || (action === 'creditApproval' && !requests.some(item => !item.approved))}>
          {saving ? tr("Saving…") : draft ? tr("Save draft") : titles[action]}
        </button>}
      </div>
    </form>
  </dialog>
}
