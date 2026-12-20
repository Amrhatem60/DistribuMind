import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { apiRequest, listAllPages } from '../../services/api'

export default function WarehouseAssignmentsDialog({ warehouse, onClose, onChanged }) {
  const {t:tr,error:localError,date}=useI18n('operations')
  const dialog = useRef(null)
  const [record, setRecord] = useState(warehouse)
  const [terms, setTerms] = useState([])
  const [users, setUsers] = useState([])
  const [ready, setReady] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [message, setMessage] = useState('')
  const [action, setAction] = useState('primary')
  const [target, setTarget] = useState('')
  const [reason, setReason] = useState('')
  const path = `/warehouses/${warehouse.id}`
  useEffect(() => {
    const element = dialog.current
    element.showModal()
    let active = true
    Promise.all([apiRequest(path + '/assignments'), listAllPages('/users')]).then(([history, people]) => {
      if (active) { setTerms(history); setUsers(people); setReady(true) }
    }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false; element.close() }
  }, [path])
  const primary = terms.find(t => t.kind === 'PRIMARY_MANAGER' && !t.endsAt)
  const name = id => users.find(user => user.id === id)?.fullName ?? id
  const personAction = ['primary','member'].includes(action)
  const people = users.filter(user => user.active && user.roles.some(role => action === 'primary'
    ? role === 'WAREHOUSE' : ['WAREHOUSE','PURCHASING','DELIVERY_COORDINATOR'].includes(role)))
  const revocable = terms.filter(t => !t.endsAt && (t.kind !== 'PRIMARY_MANAGER' || !record.operationalActive))
  async function submit(event) {
    event.preventDefault()
    setBusy(true); setError(''); setMessage('')
    try {
      if (action === 'primary') await apiRequest(path + '/primary-manager', { method:'PUT',
        body: JSON.stringify({userId:target, expectedAssignmentId:primary?.id ?? null, reason}) })
      if (action === 'member') await apiRequest(path + '/assignments', { method:'POST',body:JSON.stringify({userId:target,reason}) })
      if (action === 'revoke') await apiRequest(path + '/assignments/' + target + '/revoke', {method:'POST',body:JSON.stringify({reason})})
      if (action === 'status') await apiRequest(path + '/operational-status', {method:'PUT',body:JSON.stringify({active:!record.operationalActive,reason})})
      setMessage('Warehouse administration updated.'); setTarget(''); setReason('')
      onChanged()
    } catch (cause) { setError(cause.message) } finally {
      try {
        const [current,history] = await Promise.all([apiRequest(path),apiRequest(path + '/assignments')])
        setRecord(current); setTerms(history)
      } catch (cause) { setReady(false); setError(cause.message) }
      setBusy(false)
    }
  }
  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="warehouse-admin-title"
    onCancel={event=>{event.preventDefault(); if (!busy) onClose()}}>
    <form onSubmit={submit}><div className="modal-head"><h2 id="warehouse-admin-title">{warehouse.name}{" "+tr("· Assignments")}</h2></div>
      {!ready && !error && <p role="status">{tr("Loading assignments…")}</p>}
      {ready && <>
        <p className="procurement-note">{record.operationalActive ? tr("Operational") : tr("Operations on hold")} · {primary ? 'Primary manager: ' + name(primary.userId) : tr("Assign a primary manager before activating operations.")}</p>
        <div className="modal-fields">
          <label>{tr("Action")}<select value={action} onChange={event=>{setAction(event.target.value);setTarget('')}}>
            <option value="primary">{tr("Assign primary manager")}</option><option value="member">{tr("Add member")}</option>
            <option value="revoke">{tr("Revoke assignment")}</option><option value="status">{record.operationalActive ? tr("Suspend operations") : tr("Activate operations")}</option>
          </select></label>
          {personAction && <label>{tr("Eligible account")}<select required value={target} onChange={event=>setTarget(event.target.value)}>
            <option value="">{tr("Select account…")}</option>{people.map(user=><option key={user.id} value={user.id}>{user.fullName} · {user.email}</option>)}
          </select></label>}
          {action==='revoke' && <label>{tr("Current assignment")}<select required value={target} onChange={event=>setTarget(event.target.value)}>
            <option value="">{tr("Select assignment…")}</option>{revocable.map(t=><option key={t.id} value={t.id}>{name(t.userId)} · {t.kind}</option>)}
          </select></label>}
          <label>{tr("Reason")}<input value={reason} onChange={event=>setReason(event.target.value)} required maxLength={500}/></label>
        </div>
        {!record.active && <p className="procurement-note">{tr("Activate the warehouse record before enabling operations.")}</p>}
        <details><summary>{tr("Assignment history (")}{terms.length})</summary><ul className="procurement-items">
          {terms.map(t=><li key={t.id}><strong>{name(t.userId)} · {t.kind}</strong>
            <span>{date(t.startsAt,{dateStyle:'medium',timeStyle:'short'})} · {name(t.assignedBy)} · {t.assignmentReason}</span>
            {t.endsAt && <span>{tr("Revoked")+" "}{date(t.endsAt,{dateStyle:'medium',timeStyle:'short'})} · {name(t.endedBy)} · {t.endReason}</span>}</li>)}
        </ul></details>
      </>}
      {error && <p className="error-text" role="alert">{localError(error)}</p>}{message && <p role="status">{message}</p>}
      <div className="modal-actions"><button type="button" className="secondary-button" disabled={busy} onClick={onClose}>{tr("Close")}</button>
        <button className="primary-button" disabled={!ready || busy || (action==='status' && !record.operationalActive && (!primary || !record.active))}>{busy ? tr("Saving…") : tr("Save change")}</button></div>
    </form></dialog>
}
