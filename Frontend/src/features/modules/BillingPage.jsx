import { useEffect, useRef, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest, listAllPages } from '../../services/api'
import { WorkspaceToast } from '../../components/WorkspacePrimitives'

const currency = new Intl.NumberFormat(undefined, { style: 'currency', currency: 'EGP' })
const today = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Cairo' }).format(new Date())
const titles = { draft: 'New invoice', issue: 'Issue invoice', void: 'Void draft', payment: 'Record payment', view: 'Details',
  allocate: 'Apply payment funds', credit: 'Apply customer credit', correction: 'Invoice corrections' }

export function BillingPage({ mode }) {
  const payments = mode === 'payments'
  const roles = useOutletContext()?.roles || []
  const finance = roles.includes('FINANCE')
  const canRead = finance || roles.includes('MANAGER') || (!payments && roles.includes('SALES_REP'))
  const [customers, setCustomers] = useState([])
  const [rows, setRows] = useState(null)
  const [selection, setSelection] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [page, setPage] = useState(0)
  const [revision, setRevision] = useState(0)
  const [opening, setOpening] = useState(false)

  useEffect(() => {
    if (!canRead) return
    let active = true
    listAllPages('/customers').then(result => { if (active) setCustomers(result) })
      .catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [canRead])

  useEffect(() => {
    if (!canRead) return
    const request = new AbortController()
    setRows(null)
    setError('')
    apiRequest(`/${mode}?page=${page}&size=20`, { signal: request.signal })
      .then(result => { if (!request.signal.aborted) setRows(result) })
      .catch(cause => { if (!request.signal.aborted) setError(cause.message) })
    return () => request.abort()
  }, [mode, page, revision, canRead])

  async function open(action, row) {
    setNotice('')
    setError('')
    if (action !== 'view' && action !== 'correction') { setSelection({ action, row }); return }
    setOpening(true)
    try {
      const detail = await apiRequest(`/${mode}/${row.id}`)
      if (action === 'correction') {
        const [corrections, ...receipts] = await Promise.all([
          apiRequest(`/invoices/${row.id}/corrections`),
          ...detail.paymentHistory.map(entry => apiRequest(`/payments/${entry.id}`)),
        ])
        const allocations = receipts.flatMap(payment => payment.entries
          .filter(entry => entry.invoiceId === row.id && !entry.prepaidOrderId)
          .map(entry => ({ ...entry, paymentNumber: payment.number })))
        setSelection({ action, row, detail, corrections, allocations })
      } else setSelection({ action, row, detail })
    }
    catch (cause) { setError(cause.message) }
    finally { setOpening(false) }
  }

  return <div className="page-enter">
    <div className="page-heading">
      <div><h1>{payments ? 'Payments' : 'Invoices'}</h1>
        <p>{payments ? 'Record verified receipts and track unapplied funds.' : 'Bill delivered shipments and reconcile outstanding balances.'}</p></div>
      {finance && <div className="toolbar-actions">
        {!payments && <button className="secondary-button" onClick={() => open('credit')}>{titles.credit}</button>}
        <button className="primary-button" onClick={() => open(payments ? 'payment' : 'draft')}>
          {payments ? titles.payment : titles.draft}</button>
      </div>}
    </div>
    {canRead ? <section className="panel module-panel">
      {error && <p role="alert" className="module-error">{error}</p>}
      <WorkspaceToast message={notice} onDismiss={()=>setNotice('')}/>
      <div className="table-scroll"><table className="data-table">
        <thead><tr>{(payments ? ['Payment', 'Customer', 'Payment date', 'Amount', 'Unapplied', 'Method', 'Actions']
          : ['Invoice', 'Customer', 'Due date', 'Total', 'Outstanding', 'Status', 'Actions']).map(label =>
          <th scope="col" key={label}>{label}</th>)}</tr></thead>
        <tbody>{rows?.length ? rows.map(row => <tr key={row.id}>
          <td>{row.number}</td><td>{customers.find(customer => customer.id === row.customerId)?.name || row.customerId}</td>
          <td>{payments ? row.paymentDate : row.status === 'DRAFT' ? '—' : row.dueDate}</td>
          <td>{currency.format(payments ? row.amount : row.total)}</td>
          {payments ? <><td>{currency.format(row.unallocated)}</td><td>{row.method}</td></> : <>
            <td>{row.status === 'DRAFT' ? '—' : currency.format(row.outstanding)}</td>
            <td>{row.overdue ? 'OVERDUE' : row.status.replaceAll('_', ' ')}</td>
          </>}
          <td><div className="toolbar-actions">
            <button className="secondary-button small-button" onClick={() => open('view', row)} disabled={opening}>View</button>
            {!payments && finance && row.status === 'DRAFT' &&
              <button className="secondary-button small-button" onClick={() => open('issue', row)}>Issue</button>}
            {!payments && finance && row.status === 'DRAFT' &&
              <button className="secondary-button small-button" onClick={() => open('void', row)}>Void draft</button>}
            {!payments && finance && !['DRAFT', 'VOID'].includes(row.status) &&
              <button className="secondary-button small-button" onClick={() => open('correction', row)} disabled={opening}>Corrections</button>}
            {payments && finance && Number(row.available) > 0 &&
              <button className="secondary-button small-button" onClick={() => open('allocate', row)}>Apply funds</button>}
          </div></td>
        </tr>) : <tr><td colSpan={7} className="empty-cell">
          {error ? 'Unable to load records.' : rows ? 'No records found.' : 'Loading records…'}
        </td></tr>}</tbody>
      </table></div>
      <div className="table-footer"><span>Page {page + 1}</span><div>
        <button disabled={!rows || page === 0} onClick={() => setPage(value => value - 1)}>Previous</button>
        <button disabled={rows?.length !== 20} onClick={() => setPage(value => value + 1)}>Next</button>
      </div></div>
    </section> : <p role="status">Your role does not have access to this module.</p>}
    {selection && <BillingDialog {...selection} customers={customers} payments={payments}
      onClose={() => setSelection(null)} onSaved={message => {
        setSelection(null)
        setNotice(message)
        setPage(0)
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function BillingDialog({ action, row, detail, corrections, allocations, customers, payments, onClose, onSaved }) {
  const dialog = useRef(null)
  const idempotencyKey = useRef(null)
  const [orders, setOrders] = useState(null)
  const [related, setRelated] = useState([])
  const [selected, setSelected] = useState(action === 'allocate' ? row.customerId : '')
  const [credits, setCredits] = useState([])
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [saving, setSaving] = useState(false)
  const viewing = action === 'view'

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    return () => { if (element.open) element.close() }
  }, [])

  useEffect(() => {
    if (action !== 'draft') return
    let active = true
    async function loadOrderChoices() {
      const collected = []
      for (let page = 0; active; page += 1) {
        const batch = await apiRequest(`/sales-orders?fulfilmentQueue=true&page=${page}&size=100`)
        collected.push(...batch.filter(order => ['PARTIALLY_FULFILLED', 'FULFILLED', 'SHORT_CLOSED'].includes(order.status)))
        if (batch.length < 100) break
      }
      if (active) setOrders(collected)
    }
    loadOrderChoices().catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [action])

  useEffect(() => {
    if (!selected) return
    const request = new AbortController()
    setLoading(true)
    setError('')
    const path = action === 'draft' ? `/sales-orders/${selected}/fulfilments` : `/customers/${selected}/open-invoices`
    const options = { signal: request.signal }
    const load = action === 'draft'
      ? Promise.all([apiRequest(path, options), apiRequest(`/sales-orders/${selected}/shipments`, options)])
        .then(([fulfilments, shipments]) => {
          const delivered = new Set(shipments.filter(shipment => shipment.status === 'DELIVERED').map(shipment => shipment.id))
          return fulfilments.filter(fulfilment => delivered.has(fulfilment.id))
        })
      : apiRequest(path, options)
    const creditLoad = action === 'credit' ? apiRequest(`/customers/${selected}/credits`, options) : Promise.resolve([])
    Promise.all([load, creditLoad])
      .then(([result, creditRows]) => {
        if (!request.signal.aborted) { setRelated(result); setCredits(creditRows) }
      })
      .catch(cause => { if (!request.signal.aborted) setError(cause.message) })
      .finally(() => { if (!request.signal.aborted) setLoading(false) })
    return () => request.abort()
  }, [action, selected])

  function choose(value) {
    setSelected(value)
    setRelated([])
    setLoading(Boolean(value))
  }

  async function submit(event) {
    event.preventDefault()
    if (viewing) return
    setError('')
    const fields = new FormData(event.currentTarget)
    let url = `/invoices/${row?.id}/${action}`
    let body
    if (action === 'draft') {
      const fulfilmentIds = fields.getAll('fulfilments')
      if (!fulfilmentIds.length) { setError('Choose at least one posted fulfilment.'); return }
      url = '/invoices'
      body = { salesOrderId: selected, fulfilmentIds }
    }
    if (action === 'payment') {
      const allocations = related.flatMap(invoice => {
        const amount = fields.get(`allocation-${invoice.id}`)
        return amount ? [{ invoiceId: invoice.id, amount }] : []
      })
      url = '/payments'
      body = { customerId: selected, paymentDate: fields.get('paymentDate'), amount: fields.get('amount'),
        method: fields.get('method'), reference: fields.get('reference')?.trim() || null, allocations }
    }
    if (action === 'void') body = { reason: fields.get('reason') }
    if (['allocate', 'credit'].includes(action)) {
      url = action === 'allocate' ? `/payments/${row.id}/allocations` : `/customer-credits/${fields.get('creditId')}/allocations`
      body = { invoiceId: fields.get('invoiceId'), amount: fields.get('amount') }
    }
    if (action === 'correction') {
      url = `/invoices/${row.id}/corrections`
      const allocationId = fields.get('allocationId')
      body = { paymentAllocationId: allocationId === 'void' ? null : allocationId, reason: fields.get('reason') }
    }
    const keyed = ['payment', 'allocate', 'credit', 'correction'].includes(action)
    if (keyed) {
      const signature = JSON.stringify([url, body])
      if (idempotencyKey.current?.signature !== signature) idempotencyKey.current = { signature, key: crypto.randomUUID() }
    }
    setSaving(true)
    try {
      const response = await apiRequest(url, { method: 'POST', body: body && JSON.stringify(body),
        headers: keyed ? { 'Idempotency-Key': idempotencyKey.current.key } : undefined })
      const result = response.invoice || response
      if (action === 'correction') onSaved('Correction submitted for independent review.')
      else if (['allocate', 'credit'].includes(action)) onSaved('Settlement posted.')
      else onSaved(`${result.number} · ${result.status.replaceAll('_', ' ').toLowerCase()}`)
    } catch (cause) { setError(cause.message) }
    finally { setSaving(false) }
  }

  async function approveCorrection(id) {
    setError('')
    setSaving(true)
    try {
      await apiRequest(`/invoices/${row.id}/corrections/${id}/approve`, { method: 'POST' })
      onSaved('Correction applied.')
    } catch (cause) { setError(cause.message) }
    finally { setSaving(false) }
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="billing-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={submit}>
      <div className="modal-head"><h2 id="billing-title">{titles[action]}{row && ` · ${row.number}`}</h2></div>
      {action === 'draft' && <div className="modal-fields">
        <label>Sales order<select value={selected} onChange={event => choose(event.target.value)} required disabled={!orders?.length}>
          <option value="">{orders ? 'Select…' : 'Loading sales orders…'}</option>
          {orders?.map(order => <option key={order.id} value={order.id}>{order.orderNumber}</option>)}
        </select></label>
      </div>}
      {action === 'payment' && <div className="modal-fields">
        <label>Customer<select value={selected} onChange={event => choose(event.target.value)} required>
          <option value="">Select…</option>
          {customers.map(customer => <option key={customer.id} value={customer.id}>{customer.name}</option>)}
        </select></label>
        <label>Payment date<input name="paymentDate" type="date" defaultValue={today()} required /></label>
        <label>Payment amount (EGP)<input name="amount" type="number" min="0.01" step="0.01" required /></label>
        <label>Method<select name="method"><option value="CASH">Cash</option><option value="TRANSFER">Transfer</option><option value="CHEQUE">Cheque</option></select></label>
        <label>Reference<input name="reference" maxLength={100} /></label>
      </div>}
      {loading && <p className="procurement-note" role="status">Loading records…</p>}
      {selected && !loading && !related.length && !error && <p className="procurement-note">
        {action === 'draft' ? 'This order has no delivered shipments.' : 'This customer has no outstanding invoices.'}</p>}
      {action === 'draft' && <ul className="procurement-items">{related.filter(record => record.status === 'POSTED').map(fulfilment =>
        <li key={fulfilment.id}><label><input type="checkbox" name="fulfilments" value={fulfilment.id} /> {fulfilment.number}</label></li>)}</ul>}
      {action === 'payment' && <fieldset className="procurement-line modal-fields">
        <legend>Optional allocations</legend>
        {related.map(invoice => <label key={invoice.id}>{invoice.number} · {currency.format(invoice.outstanding)} available
          <input type="number" min="0.01" max={invoice.outstanding} step="0.01" name={`allocation-${invoice.id}`} /></label>)}
      </fieldset>}
      {action === 'credit' && <div className="modal-fields">
        <label>Customer<select value={selected} onChange={event => choose(event.target.value)} required>
          <option value="">Select customer</option>
          {customers.map(customer => <option key={customer.id} value={customer.id}>{customer.name}</option>)}
        </select></label>
        <label>Available credit<select name="creditId" required>
          <option value="">Select customer credit</option>
          {credits.filter(credit => Number(credit.remaining) > 0).map(credit =>
            <option key={credit.id} value={credit.id}>{credit.number} · {currency.format(credit.remaining)}</option>)}
        </select></label>
        {credits.some(credit => Number(credit.remaining) > 0) &&
          <p className="procurement-note">Remaining credit can settle an invoice. Cash refunds require separate authorization.</p>}
      </div>}
      {['allocate', 'credit'].includes(action) && <div className="modal-fields">
        {action === 'allocate' && <p className="procurement-note">{currency.format(row.available)} available to apply</p>}
        <label>Open invoice<select name="invoiceId" required>
          <option value="">Select invoice</option>
          {related.map(invoice => <option key={invoice.id} value={invoice.id}>{invoice.number} · {currency.format(invoice.outstanding)}</option>)}
        </select></label>
        <label>Amount (EGP)<input name="amount" type="number" min="0.01" step="0.01" required /></label>
      </div>}
      {action === 'correction' && <>
        <ul className="procurement-items">{corrections.map(correction => <li key={correction.id}>
          <strong>{correction.reason}</strong>
          {correction.applied ? <span>Applied</span> : <button type="button" className="secondary-button" disabled={saving}
            onClick={() => approveCorrection(correction.id)}>Approve and apply</button>}
        </li>)}</ul>
        <div className="modal-fields">
          <label>Correction<select name="allocationId" required defaultValue="">
            <option value="" disabled>Select correction</option>
            {!row.allocated && !row.approvedCredits && <option value="void">Void the unpaid invoice</option>}
            {allocations.map(entry =>
              <option key={entry.id} value={entry.id}>Reverse {entry.paymentNumber} · {currency.format(entry.amount)}</option>)}
          </select></label>
          <label>Reason<input name="reason" maxLength={1000} required /></label>
        </div>
      </>}
      {action === 'void' && <div className="modal-fields"><label>Reason<input name="reason" maxLength={1000} required /></label></div>}
      {action === 'issue' && <p className="procurement-note">Issue an invoice for {currency.format(row.total)}?</p>}
      {viewing && payments && <p className="procurement-note">
        {currency.format(detail.unallocated)} unapplied · {currency.format(detail.available)} available after order commitments
      </p>}
      {viewing && <ul className="procurement-items">{payments ? detail.allocations.map(allocation =>
        <li key={allocation.invoiceId}><span>{allocation.invoiceId} · {currency.format(allocation.amount)}</span></li>) : detail.items.map((item, index) =>
        <li key={item.fulfilmentItemId || index}><strong>{item.quantity} × {currency.format(item.unitPrice)}</strong>
          <span>Discount {currency.format(item.discount)} · Net {currency.format(item.total)}</span></li>)}</ul>}
      {viewing&&!payments&&detail.paymentHistory?.length>0&&<section aria-label="Recent payment allocations">
        <h3>Recent payment allocations</h3>
        <ol className="procurement-items">{detail.paymentHistory.map(entry=><li key={entry.id}>
          <strong>{entry.number}</strong><time dateTime={entry.date}>{entry.date}</time>
          <span>{currency.format(entry.allocatedAmount)}</span>
        </li>)}</ol>
      </section>}
      {error && <p role="alert" className="error-text">{error}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" disabled={saving} onClick={onClose}>Close</button>
        {!viewing && <button className="primary-button" disabled={saving || loading ||
          (['draft', 'allocate', 'credit'].includes(action) && !related.length)}>
          {saving ? 'Saving…' : action === 'draft' ? 'Save draft' : titles[action]}</button>}
      </div>
    </form>
  </dialog>
}
