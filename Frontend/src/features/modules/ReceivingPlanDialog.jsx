import { useEffect, useRef, useState } from 'react'
import { apiRequest } from '../../services/api'

export default function ReceivingPlanDialog({ record, action, onClose, onSaved }) {
  const dialog = useRef(null)
  const [data, setData] = useState(null)
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const path = `/purchase-orders/${record.id}/receiving-plans`
  const reconciling = action.key === 'reconcile'
  const [disposition, setDisposition] = useState('REALLOCATE')
  const closing = reconciling && disposition === 'CLOSE'
  const proposing = action.key === 'allocate' || reconciling
  useEffect(() => {
    const element = dialog.current
    element.showModal()
    let current = true
    Promise.all([apiRequest(path), apiRequest(proposing ? '/warehouses/assigned' : '/warehouses')]).then(([history, warehouses]) => {
      if (current) setData({ history, warehouses })
    }).catch(cause => { if (current) setError(cause.message) })
    return () => { current = false; element.close() }
  }, [path, proposing])
  const latest = data?.history[0]
  const pending = latest?.state === 'PROPOSED' ? latest : null
  const sites = data?.warehouses.filter(site => site.operationalActive) || []
  async function submit(event) {
    event.preventDefault()
    const fields = new FormData(event.currentTarget)
    setError('')
    setSaving(true)
    try {
      if (proposing) {
        const allocations = record.items.flatMap(line => sites.flatMap(site => {
          const quantity = fields.get(`${line.id}-${site.id}`)
          return quantity ? [{ lineId: line.id, warehouseId: site.id, quantity }] : []
        }))
        const plan = {
          expectedRevision: latest?.id || null, defaultWarehouseId: fields.get('default') || null,
          allocations, reason: fields.get('reason'),
        }
        const reconciliation = { action: disposition, plan, commitmentEvidence: fields.get('commitmentEvidence') }
        await apiRequest(reconciling ? `/purchase-orders/${record.id}/receiving-reconciliation` : path,
          { method: 'POST', body: JSON.stringify(reconciling ? reconciliation : plan) })
      } else {
        const approve = action.key === 'approve' ? `/purchase-orders/${record.id}/approve` : `${path}/${pending.id}/approve`
        await apiRequest(approve, { method: 'POST' })
      }
      onSaved(proposing ? 'Receiving allocation submitted for independent review.' : 'Receiving allocation approved.')
    } catch (cause) { setError(cause.message) } finally { setSaving(false) }
  }
  return <dialog className="modal procurement-dialog" ref={dialog} aria-labelledby="receiving-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={submit}><div className="modal-head"><h2 id="receiving-title">{action.label} · {record.poNumber}</h2></div>
      {!data && !error && <p role="status">Loading receiving plan…</p>}
      {data && proposing && <>
        {reconciling && <div className="modal-fields"><label>Reconciliation outcome<select value={disposition} onChange={event => setDisposition(event.target.value)}><option value="REALLOCATE">Approve new receiving authority</option><option value="CLOSE">Close remaining commitment</option></select></label><label>Supplier commitment evidence<input name="commitmentEvidence" required maxLength={500} /></label></div>}
        {!closing && <><div className="modal-fields"><label>Default receiving warehouse<select name="default"><option value="">Select per line</option>
          {sites.map(site => <option key={site.id} value={site.id}>{site.name}</option>)}</select></label></div>
        <p className="procurement-note">Leave a line blank to send its outstanding quantity to the default warehouse. For a split, enter the full outstanding quantity across its destinations.</p>
        {sites.length > 0 && record.items.map(line => <fieldset className="procurement-line modal-fields" key={line.id}>
          <legend>{line.sku} · {line.outstandingQuantity} outstanding</legend>
          {sites.map(site => <label key={site.id}>{site.name}<input type="number" min="0.001" max={line.outstandingQuantity}
            step="0.001" name={`${line.id}-${site.id}`} /></label>)}
        </fieldset>)}
        {!sites.length && <p role="status" className="procurement-note">{data.warehouses.length ? "Your assigned warehouses are awaiting activation. Ask an administrator to open Warehouses, assign an active primary manager and activate operations." : "You have no receiving warehouse assignment. Ask an administrator to open Warehouses and add your Purchasing account to an operational warehouse."}</p>}
        </>}
        <div className="modal-fields"><label>Reason for this decision<input required name="reason" maxLength={500} /></label></div>
      </>}
      {data && !proposing && !pending && <p role="status">Purchasing must submit a receiving plan before approval.</p>}
      {data?.history.map(revision => <details key={revision.id} open={revision.id === pending?.id}>
        <summary>{revision.state} · {revision.reason}</summary>
        {revision.reconciliationAction && <p>{revision.reconciliationAction === 'CLOSE' ? 'Close commitment' : 'Approve new receiving authority'} ? Previous state {revision.priorStatus} ? Evidence {revision.commitmentEvidence}</p>}
        <ul>{revision.allocations.map(row => <li key={row.lineId + row.warehouseId}>
          {record.items.find(line => line.id === row.lineId)?.sku ?? row.lineId} · {data.warehouses.find(site => site.id === row.warehouseId)?.name ?? row.warehouseId} · {row.quantity}
        </li>)}</ul></details>)}
      {error && <p role="alert" className="error-text">{error}</p>}
      <div className="modal-actions"><button type="button" className="secondary-button" onClick={onClose} disabled={saving}>Close</button>
        <button className="primary-button" disabled={saving || !data || (proposing ? !closing && !sites.length : !pending)}>
          {saving ? 'Saving…' : proposing ? 'Submit allocation' : 'Approve'}
        </button></div>
    </form></dialog>
}
