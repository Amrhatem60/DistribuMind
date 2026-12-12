import { useEffect, useRef, useState } from 'react'
import { apiRequest, listAllPages } from '../../services/api'

const labels = {
  VERIFY_SITE: 'Verify source evidence', REVIEW_FINANCE: 'Review financial evidence', POST: 'Post correction',
  RESUBMIT: 'Request fresh review', REJECT: 'Reject request', ESCALATE: 'Escalate hold',
}
const human = text => text?.replaceAll('_', ' ').toLowerCase()
const send = (path, body) => apiRequest(path, { method: 'POST', body: JSON.stringify(body) })
const asInstant = value => value ? new Date(value).toISOString() : null

export default function ReceiptIntegrityDialog({ action, record, onClose, onSaved }) {
  const dialog = useRef(null)
  const retry = useRef(null)
  const [data, setData] = useState(null)
  const [orders, setOrders] = useState([])
  const [sourceOrder, setSourceOrder] = useState('')
  const [selected, setSelected] = useState(null)
  const [saving, setSaving] = useState(false)
  const [message, setMessage] = useState('')
  const [error, setError] = useState('')
  const queue = action.key === 'correctionQueue'
  const replacement = action.key === 'replacement'
  const base = `/goods-receipts/${record?.id}`

  async function load() {
    if (queue) {
      const [cases, replacements] = await Promise.all([apiRequest('/receipt-correction-reviews'), apiRequest('/replacement-reviews')])
      return { cases, replacements }
    }
    if (replacement) return { cases: [], reviewers: await apiRequest(`/purchase-orders/${record.id}/replacement-reviewers`) }
    const [cases, reviewers, custody] = await Promise.all([
      apiRequest(`${base}/corrections`), apiRequest(`${base}/correction-reviewers`), apiRequest(`${base}/rejected-custody`),
    ])
    return { cases, reviewers, custody }
  }

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    let active = true
    load().then(result => { if (active) setData(result) }).catch(cause => { if (active) setError(cause.message) })
    if (replacement) listAllPages('/purchase-orders').then(result => { if (active) setOrders(result) })
      .catch(cause => { if (active) setError(cause.message) })
    return () => { active = false; element.close() }
  // The dialog is mounted for a single action and record.
  }, [])

  async function execute(event, path, body, success, keyed = true) {
    event.preventDefault()
    const signature = JSON.stringify([path, body])
    if (retry.current?.signature !== signature) retry.current = { signature, key: crypto.randomUUID() }
    setSaving(true)
    setError('')
    setMessage('')
    try {
      const result = await send(path, keyed ? { ...body, operationKey: retry.current.key } : body)
      retry.current = null
      if (replacement) { onSaved(success); return }
      setSelected(null)
      setMessage(result?.state === 'FINANCE_HOLD' ? `Financial hold · ${human(result.holdReason)}` : success)
      setData(await load())
    } catch (cause) { setError(cause.message) }
    finally { setSaving(false) }
  }

  function requestCorrection(event) {
    const fields = Object.fromEntries(new FormData(event.currentTarget))
    return execute(event, `${base}/corrections`, fields, 'Submitted for independent verification.')
  }

  function command(event, item, name) {
    const fields = new FormData(event.currentTarget)
    const body = { action: name, expectedRevision: item.revision, note: fields.get('note') || null }
    if (name === 'REVIEW_FINANCE') body.financeEvidence = {
      scope: fields.has('scopeConfirmed') ? item.expectedFinanceScope : null,
      obligation: fields.get('obligation'), supplierReference: fields.get('supplierReference'),
      periodReference: fields.get('periodReference'), sourcePeriodEligible: fields.has('sourcePeriodEligible'),
      periodStart: asInstant(fields.get('periodStart')), periodEnd: asInstant(fields.get('periodEnd')),
      expiresAt: asInstant(fields.get('expiresAt')), valueApproved: fields.has('valueApproved'),
    }
    return execute(event, `/goods-receipts/${item.receiptId}/corrections/${item.id}/commands`, body, 'Review action recorded.')
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="receipt-integrity-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <div className="modal-head"><h2 id="receipt-integrity-title">{action.label}{record ? ` · ${record.receiptNumber || record.poNumber}` : ''}</h2></div>
    {!data && !error && <p role="status">Loading procurement records…</p>}
    {replacement && data && <form onSubmit={event => {
      const fields = Object.fromEntries(new FormData(event.currentTarget))
      fields.rejectedReceiptLine ||= null
      execute(event, `/purchase-orders/${record.id}/replacement-links`, fields, 'Replacement submitted for Finance review.', false)
    }} className="modal-fields">
      <label>Replacement line<select name="replacementLine" required><option value="">Select…</option>{record.items.map(item => <option key={item.id} value={item.id}>{item.productName}</option>)}</select></label>
      <label>Original purchase order<select required value={sourceOrder} onChange={event => setSourceOrder(event.target.value)}><option value="">Select…</option>{orders.filter(o => o.id !== record.id).map(o => <option key={o.id} value={o.id}>{o.poNumber}</option>)}</select></label>
      <label>Original line<select name="originalLine" required key={sourceOrder}><option value="">Select…</option>{orders.find(o => o.id === sourceOrder)?.items.map(item => <option key={item.id} value={item.id}>{item.productName}</option>)}</select></label>
      <label>Rejected receipt line ID<input name="rejectedReceiptLine" placeholder="Leave empty for an original cancelled line" /></label>
      <label>Commercial arrangement<select name="arrangement"><option value="FREE">Free fulfilment of original commitment</option><option value="PAID">New paid commitment</option></select></label>
      <label>Independent Finance reviewer<select name="financeReviewer" required><option value="">Select?</option>
        {data.reviewers.map(reviewer => <option key={reviewer.id} value={reviewer.id}>{reviewer.name}</option>)}</select></label>
      <label>Supplier commitment evidence<input name="commercialEvidence" required maxLength={500} /></label>
      <button className="primary-button" disabled={saving || !data.reviewers.length}>Submit replacement link</button>
    </form>}
    {!queue && !replacement && data && <>
      <form onSubmit={requestCorrection} className="modal-fields">
        <label>Original receipt line<select name="receiptItemId" required><option value="">Select…</option>
          {record.items.map(line => <option key={line.id} value={line.id}>{line.productName} · {line.receivedQuantity} physical · {line.acceptedQuantity} accepted</option>)}</select></label>
        <label>Accepted quantity recorded in error<input name="accepted" type="number" step="0.001" min="0" defaultValue="0" required /></label>
        <label>Rejected quantity recorded in error<input name="rejected" type="number" step="0.001" min="0" defaultValue="0" required /></label>
        <label>Independent Finance reviewer<select name="financeReviewerId" required><option value="">Select…</option>
          {data.reviewers.map(reviewer => <option key={reviewer.id} value={reviewer.id}>{reviewer.name}</option>)}</select></label>
        <label>Source evidence reference<input name="sourceReference" maxLength={240} required /></label>
        <label>Reason for the correction<input name="reason" maxLength={500} required /></label>
        <button className="primary-button" disabled={saving || !data.reviewers.length}>Submit correction</button>
        {!data.reviewers.length && <p role="status">No independent Finance reviewer is available.</p>}
      </form>
      {data.custody.map(item => <details key={item.receiptItemId} className="procurement-line">
        <summary>{item.product} · {item.remaining} of {item.recorded} rejected units in custody</summary>
        <p>{item.verified ? `Location ${item.location}` : 'Custody evidence is missing. These units are held.'}</p>
        {item.canConfirmHandover && Number(item.remaining) > 0 && <form className="modal-fields" onSubmit={event => {
          const fields = Object.fromEntries(new FormData(event.currentTarget))
          execute(event, `${base}/rejected-custody/${item.receiptItemId}/handover`, fields, 'Rejected custody handover recorded.')
        }}>
          <label>Units physically handed over<input type="number" name="quantity" min="0.001" max={item.remaining} step="0.001" required /></label>
          <label>Verified handover reference<input name="evidence" maxLength={500} required /></label>
          <button className="secondary-button" disabled={saving}>Confirm handover</button>
        </form>}
      </details>)}
    </>}
    {queue && data?.replacements.map(item => <details className="procurement-line" key={item.replacementLine}>
      <summary>Replacement · {item.quantity} units · {human(item.arrangement)} · {item.financeReviewed ? 'reviewed' : 'awaiting review'}</summary>
      <p>Original line <code>{item.originalLine}</code> ? Commercial unit price {item.commercialUnitPrice} EGP</p>
      <p>{item.commercialEvidence}{item.costEvidence ? ` ? ${item.costEvidence}` : ''}</p>
      {!item.financeReviewed && <form className="modal-fields" onSubmit={event => {
        const fields = Object.fromEntries(new FormData(event.currentTarget))
        execute(event, `/replacement-reviews/${item.replacementLine}`, fields, 'Replacement cost evidence verified.', false)
      }}><label>Verified cost evidence<input name="costEvidence" maxLength={500} required /></label>
        <label>Verified inventory unit cost (EGP)<input type="number" name="valuationUnitCost" min="0" step="0.0001" required /></label>
        <button className="secondary-button" disabled={saving}>Verify cost evidence</button></form>}
    </details>)}
    {queue && data && !data.cases.length && !data.replacements.length && <p>No cases are assigned to you.</p>}
    {data?.cases.map(item => <details className="procurement-line" key={item.id}>
      <summary>{item.receiptNumber} · {item.product} · {human(item.state)}</summary>
      <p>Gross {item.grossPhysical} physical, {item.grossAccepted} accepted. Requested reduction {item.approvedAcceptedCorrection} accepted, {item.approvedRejectedCorrection} rejected.</p>
      <p>{item.reason} · Evidence {item.sourceReference} · Revision {item.revision}</p>
      {item.holdReason && <p role="status">Financial hold · {human(item.holdReason)}</p>}
      <ol>{item.history.map((entry, index) => <li key={`${entry.recordedAt}-${index}`}>{human(entry.action)} · {human(entry.state)} · {new Date(entry.recordedAt).toLocaleString()}{entry.note ? ` ? ${entry.note}` : ''}</li>)}</ol>
      {item.financeEvidence && <p>Supplier evidence {item.financeEvidence.supplierReference || 'unverified'} · Period {item.financeEvidence.periodReference || 'unverified'}</p>}
      <div className="toolbar-actions">{item.actions.map(name => <button type="button" className="secondary-button" key={name} disabled={saving}
        onClick={() => setSelected({ id: item.id, name })}>{labels[name]}</button>)}</div>
      {selected?.id === item.id && <form key={selected.name} className="modal-fields" onSubmit={event => command(event, item, selected.name)}>
        {selected.name === 'REVIEW_FINANCE' ? <>
          <label><input type="checkbox" name="scopeConfirmed" /> Evidence matches this supplier, order, receipt line, warehouse, date and quantities</label>
          <label>Supplier obligation status<select name="obligation"><option value="UNKNOWN">Unknown</option><option value="CLEAR">Verified clear for this correction</option><option value="MATCHED">Matched</option><option value="DISPUTED">Disputed</option></select></label>
          <label>External supplier evidence reference<input name="supplierReference" maxLength={240} /></label>
          <label>External period evidence reference<input name="periodReference" maxLength={240} /></label>
          <label>Posting window starts (local time)<input type="datetime-local" name="periodStart" /></label>
          <label>Posting window ends (local time)<input type="datetime-local" name="periodEnd" /></label>
          <label>Evidence expires (local time)<input type="datetime-local" name="expiresAt" /></label>
          <label><input type="checkbox" name="sourcePeriodEligible" /> Original receipt period is eligible</label>
          {Number(item.approvedAcceptedCorrection) > 0 && <label><input type="checkbox" name="valueApproved" /> Approve reversal at the original captured value</label>}
        </> : selected.name !== 'POST' && <label>{selected.name === 'VERIFY_SITE' ? 'Verify original quantity, unit and custody evidence' : 'Reason'}
          <input name="note" maxLength={500} required /></label>}
        {selected.name === 'POST' && <p>Apply this verified reduction to procurement history and any accepted stock.</p>}
        <button className="primary-button" disabled={saving}>{selected.name === 'POST' ? 'Confirm correction' : 'Record decision'}</button>
      </form>}
    </details>)}
    {error && <p className="error-text" role="alert">{error}</p>}
    {message && <p role="status">{message}</p>}
    <div className="modal-actions"><button type="button" className="secondary-button" disabled={saving} onClick={onClose}>Close</button></div>
  </dialog>
}
