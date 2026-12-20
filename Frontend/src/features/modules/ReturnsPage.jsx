import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest, listAllPages } from '../../services/api'

const titles = { create: 'New return', inspect: 'Inspect return', approve: 'Approve return', receive: 'Receive return', view: 'Return details' }

export function ReturnsPage() {
  const {t:tr,error:localError,status:localStatus,date}=useI18n('operations')
  const roles = useOutletContext()?.roles || []
  const warehouse = roles.some(role=>['WAREHOUSE','SUPER_ADMIN'].includes(role))
  const finance = roles.some(role=>['FINANCE','SUPER_ADMIN'].includes(role))
  const allowed = warehouse || finance || roles.some(role => ['MANAGER', 'SALES_REP', 'SUPER_ADMIN'].includes(role))
  const [records, setRecords] = useState(null)
  const [products, setProducts] = useState([])
  const [warehouses, setWarehouses] = useState([])
  const [operation, setOperation] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [revision, setRevision] = useState(0)

  useEffect(() => {
    if (!allowed) return
    let active = true
    Promise.all([listAllPages('/products'), warehouse ? apiRequest('/warehouses') : []]).then(([items, locations]) => {
      if (active) { setProducts(items); setWarehouses(locations.filter(location => location.active)) }
    }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [allowed, warehouse])

  useEffect(() => {
    if (!allowed) return
    const request = new AbortController()
    apiRequest('/returns', { signal: request.signal }).then(result => {
      if (!request.signal.aborted) setRecords(result)
    }).catch(cause => { if (!request.signal.aborted) setError(cause.message) })
    return () => request.abort()
  }, [allowed, revision])

  function open(action, record) {
    setNotice('')
    setOperation({ action, record })
  }

  return <div className="page-enter">
    <div className="page-heading"><div><h1>{tr("Returns")}</h1><p>{tr("Inspect and receive delivered goods before Finance approves credit.")}</p></div>
      {warehouse && <button className="primary-button" onClick={() => open('create')}>{tr("New return")}</button>}</div>
    {allowed ? <section className="panel module-panel">
      {error && <p role="alert" className="module-error">{localError(error)}</p>}
      {notice && <p role="status" className="procurement-success">{localError(notice)}</p>}
      <div className="table-scroll"><table className="data-table">
        <thead><tr>{['Return', 'Created', 'Items', 'Reason', 'Status', 'Actions'].map(label => <th key={label} scope="col">{tr(label)}</th>)}</tr></thead>
        <tbody>{records?.length ? records.map(record => <tr key={record.id}>
          <td>{record.number}</td><td>{date(record.createdAt)}</td>
          <td>{record.items.length}</td><td>{record.reason}</td><td>{localStatus(record.status)}</td>
          <td><div className="toolbar-actions">
            <button className="secondary-button small-button" onClick={() => open('view', record)}>{tr("View")}</button>
            {warehouse && record.status === 'REQUESTED' &&
              <button className="secondary-button small-button" onClick={() => open('inspect', record)}>{tr("Inspect")}</button>}
            {finance && record.status === 'RECEIVED' &&
              <button className="secondary-button small-button" onClick={() => open('approve', record)}>{tr("Approve credit")}</button>}
            {warehouse && record.status === 'INSPECTED' &&
              <button className="secondary-button small-button" onClick={() => open('receive', record)}>{tr("Receive")}</button>}
          </div></td>
        </tr>) : <tr><td className="empty-cell" colSpan={6}>
          {error ? tr("Unable to load returns.") : records ? tr("No returns found.") : tr("Loading returns…")}
        </td></tr>}</tbody>
      </table></div>
    </section> : <p role="status">{tr("Your role does not have access to returns.")}</p>}
    {operation && <ReturnDialog {...operation} products={products} warehouses={warehouses}
      onClose={() => setOperation(null)} onSaved={record => {
        setOperation(null)
        setNotice(`${record.number} · ${record.status.toLowerCase()}`)
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function ReturnDialog({ action, record, products, warehouses, onClose, onSaved }) {
  const {t:tr,error:localError}=useI18n('operations')
  const dialog = useRef(null)
  const [invoices, setInvoices] = useState(null)
  const [invoice, setInvoice] = useState('')
  const [items, setItems] = useState([])
  const [dispositions, setDispositions] = useState({})
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const create = action === 'create'
  const viewing = action === 'view'

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    return () => { if (element.open) element.close() }
  }, [])

  useEffect(() => {
    if (!create) return
    let active = true
    async function loadInvoices() {
      const available = []
      for (let page = 0; active; page += 1) {
        const batch = await apiRequest(`/returns/eligible-invoices?page=${page}&size=100`)
        available.push(...batch)
        if (batch.length < 100) break
      }
      if (active) setInvoices(available)
    }
    loadInvoices().catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [create])

  useEffect(() => {
    if (!invoice) return
    const request = new AbortController()
    apiRequest(`/returns/eligible-invoices/${invoice}`, { signal: request.signal }).then(result => {
      if (!request.signal.aborted) setItems(result)
    }).catch(cause => { if (!request.signal.aborted) setError(cause.message) })
      .finally(() => { if (!request.signal.aborted) setLoading(false) })
    return () => request.abort()
  }, [invoice])

  const productName = id => products.find(product => product.id === id)?.name || id

  async function submit(event) {
    event.preventDefault()
    if (viewing) return
    setError('')
    const form = new FormData(event.currentTarget)
    let body
    if (create) {
      const requested = items.flatMap(item => {
        const quantity = form.get(`quantity-${item.fulfilmentItemId}`)
        return quantity ? [{ fulfilmentItemId: item.fulfilmentItemId, quantity }] : []
      })
      if (!requested.length) { setError('Enter a quantity for at least one item.'); return }
      body = { invoiceId: invoice, reason: form.get('reason'), items: requested }
    }
    if (action === 'inspect') body = { items: record.items.map(item => ({
      returnItemId: item.id,
      disposition: form.get(`disposition-${item.id}`),
      warehouseId: form.get(`warehouse-${item.id}`) || null,
      notes: form.get(`notes-${item.id}`)?.trim() || null,
    })) }
    setSaving(true)
    try {
      onSaved(await apiRequest(create ? '/returns' : `/returns/${record.id}/${action}`, {
        method: 'POST', body: body && JSON.stringify(body),
      }))
    } catch (cause) { setError(cause.message) }
    finally { setSaving(false) }
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="return-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={submit}>
      <div className="modal-head"><h2 id="return-title">{tr(titles[action])}{record && ` · ${record.number}`}</h2></div>
      {create && <>
        <div className="modal-fields">
          <label>{tr("Issued invoice")}<select value={invoice} required onChange={event => {
            setInvoice(event.target.value); setItems([]); setLoading(Boolean(event.target.value)); setError('')
          }}><option value="">{invoices ? tr("Select…") : tr("Loading invoices…")}</option>
            {invoices?.map(item => <option key={item.id} value={item.id}>{item.number}</option>)}
          </select></label>
          <label>{tr("Reason")}<input name="reason" maxLength={1000} required /></label>
        </div>
        {loading && <p className="procurement-note" role="status">{tr("Loading eligible items…")}</p>}
        {invoice && !loading && !items.length && !error && <p className="procurement-note">{tr("No remaining quantity is eligible for return.")}</p>}
        <div className="modal-fields">{items.map(item => <label key={item.fulfilmentItemId}>
          {productName(item.productId)} · {item.remaining}{" "+tr("available")+" "}<input type="number" name={`quantity-${item.fulfilmentItemId}`} min="0.001" max={item.remaining} step="0.001" />
        </label>)}</div>
      </>}
      {action === 'inspect' && record.items.map(item => <fieldset key={item.id} className="procurement-line modal-fields">
        <legend>{productName(item.productId)} · {item.quantity}</legend>
        <label>{tr("Disposition")}<select name={`disposition-${item.id}`} required value={dispositions[item.id] || ''}
          onChange={event => setDispositions({ ...dispositions, [item.id]: event.target.value })}>
          <option value="">{tr("Select…")}</option><option value="RESTOCKABLE">{tr("Restockable")}</option>
          <option value="DAMAGED">{tr("Damaged")}</option><option value="REJECTED">{tr("Rejected")}</option>
        </select></label>
        {dispositions[item.id] === 'RESTOCKABLE' && <label>{tr("Warehouse")}<select name={`warehouse-${item.id}`} required>
          <option value="">{tr("Select…")}</option>{warehouses.map(location => <option key={location.id} value={location.id}>{location.name}</option>)}
        </select></label>}
        <label>{tr("Inspection notes")}<input name={`notes-${item.id}`} maxLength={1000} /></label>
      </fieldset>)}
      {viewing && <ul className="procurement-items">{record.items.map(item => <li key={item.id}>
        <strong>{productName(item.productId)}</strong><span>{item.quantity} · {item.disposition}</span>
      </li>)}</ul>}
      {action === 'approve' && <p className="procurement-note">{tr("Approve the accepted items and apply their credit to the original invoice?")}</p>}
      {action === 'receive' && <p className="procurement-note">{tr("Receive the return and post stock for the restockable items?")}</p>}
      {error && <p role="alert" className="error-text">{localError(error)}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" onClick={onClose} disabled={saving}>{tr("Close")}</button>
        {!viewing && <button className="primary-button" disabled={saving || (create && (loading || !items.length))}>
          {saving ? tr("Saving…") : create ? tr("Save request") : titles[action]}
        </button>}
      </div>
    </form>
  </dialog>
}
