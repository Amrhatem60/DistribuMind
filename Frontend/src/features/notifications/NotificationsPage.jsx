import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useState } from 'react'
import { Link, useOutletContext } from 'react-router-dom'
import { Bell } from 'lucide-react'
import { apiRequest, listAllPages } from '../../services/api'
import './notifications.css'

const changed = () => window.dispatchEvent(new Event('distribumind:notifications-updated'))

export function NotificationsPage() {
  const {t, date, number, status, error: localError} = useI18n('notifications')
  const timestamp = value => date(value,{dateStyle:'medium',timeStyle:'short'})
  const user = useOutletContext()
  const [unread, setUnread] = useState(false)
  const [page, setPage] = useState(0)
  const [result, setResult] = useState(null)
  const [refresh, setRefresh] = useState(0)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    setResult(null)
    setError('')
    apiRequest(`/notifications?unreadOnly=${unread}&page=${page}&size=20`, { signal: controller.signal })
      .then(setResult).catch(cause => { if (!controller.signal.aborted) setError(cause.message) })
    return () => controller.abort()
  }, [unread, page, refresh])

  async function read(id) {
    setBusy(true)
    setError('')
    try {
      await apiRequest(`/notifications/${id ? `${id}/read` : 'read-all'}`, { method: 'PATCH' })
      if (unread && !id) setPage(0)
      else if (unread && page > 0 && result?.content.length === 1) setPage(page - 1)
      setRefresh(value => value + 1)
      changed()
    } catch (cause) { setError(cause.message) }
    finally { setBusy(false) }
  }

  return <main className="page-enter phase-e-notices">
    <header className="workspace-heading"><div><h1>{t('Notifications')}</h1><p>{t('Read announcements and operational alerts.')}</p></div>
      {user?.roles?.some(role => ['ADMIN', 'SUPER_ADMIN'].includes(role)) &&
        <Link className="secondary-button" to="/notification-management">{t('Notification management')}</Link>}
    </header>
    <section className="panel">
      <div className="phase-e-notice-controls">
        <label><input type="checkbox" checked={unread} onChange={event => { setUnread(event.target.checked); setPage(0) }} /> {t('Unread only')}</label>
        <button type="button" className="secondary-button" disabled={busy} onClick={() => read(null)}>{t('Mark all read')}</button>
      </div>
      {error && <p className="module-error" role="alert">{localError(error)}</p>}
      {!result && !error && <p role="status">{t('Loading notifications…')}</p>}
      {result?.content.length === 0 && <div className="workspace-empty"><Bell size={22} aria-hidden="true" />
        <strong>{t(unread ? 'No unread notifications' : 'No notifications yet')}</strong></div>}
      {result?.content.length > 0 && <ul className="phase-e-notice-list">
        {result.content.map(notice => <li key={notice.id}>
          <div><h2>{notice.title || status(notice.type)}</h2><p>{notice.message}</p>
            <small>{timestamp(notice.createdAt)} · {t(notice.read ? 'Read' : 'Unread')}{notice.priority === 'HIGH' && ' · High priority'}</small>
          </div>
          {!notice.read && <button type="button" className="secondary-button" disabled={busy}
            onClick={() => read(notice.id)}>{t('Mark as read')}</button>}
        </li>)}
      </ul>}
      {result?.totalPages > 1 && <div className="phase-e-notice-controls">
        <button className="secondary-button" disabled={busy || page === 0} onClick={() => setPage(page - 1)}>{t('Previous')}</button>
        <span>{t('Page {page} of {total}',{page:number(page+1),total:number(result.totalPages)})}</span>
        <button className="secondary-button" disabled={busy || page + 1 >= result.totalPages} onClick={() => setPage(page + 1)}>{t('Next')}</button>
      </div>}
    </section>
  </main>
}

const blank = { title: '', message: '', priority: 'NORMAL', audience: { all: false, users: [], roles: [], warehouses: [] } }
const selected = event => [...event.target.selectedOptions].map(option => option.value)
const json = body => ({ method: 'POST', body: JSON.stringify(body) })

export function NotificationManagement() {
  const {t, date, number, status, role, plural, error: localError} = useI18n('notifications')
  const timestamp = value => date(value,{dateStyle:'medium',timeStyle:'short'})
  const roles = useOutletContext()?.roles
  const permitted = roles?.some(role => ['ADMIN', 'SUPER_ADMIN'].includes(role))
  const [draft, setDraft] = useState(blank)
  const [options, setOptions] = useState(null)
  const [history, setHistory] = useState(null)
  const [preview, setPreview] = useState(null)
  const [details, setDetails] = useState(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  useEffect(() => {
    if (!permitted) return
    let active = true
    Promise.all([listAllPages('/users'), apiRequest('/roles'), apiRequest('/warehouses'), apiRequest('/notification-management')])
      .then(([users, roles, warehouses, history]) => {
        if (active) {
          setOptions({ users: users.filter(user => user.active), roles, warehouses: warehouses.filter(row => row.active) })
          setHistory(history)
        }
      }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [permitted])

  function update(next) {
    setDraft(current => ({ ...current, ...next }))
    setPreview(null)
    setNotice('')
  }

  async function task(operation) {
    setBusy(true)
    setError('')
    try { await operation() }
    catch (cause) { setError(cause.message) }
    finally { setBusy(false) }
  }

  async function review(event) {
    event.preventDefault()
    await task(async () => {
      const result = await apiRequest('/notification-management/preview', json(draft))
      setPreview({ ...result, requestId: crypto.randomUUID() })
    })
  }

  async function send() {
    await task(async () => {
      const count = await apiRequest('/notification-management/send', json({
        draft, requestId: preview.requestId, fingerprint: preview.fingerprint,
      }))
      setDraft(blank)
      setPreview(null)
      setNotice(count)
      changed()
      setHistory(await apiRequest('/notification-management'))
    })
  }

  async function viewRecipients(row) {
    await task(async () => setDetails({ ...row, deliveries: await apiRequest(`/notification-management/${row.id}/recipients`) }))
  }

  return <main className="page-enter phase-e-notices">
    <header className="workspace-heading"><div><h1>{t('Notification management')}</h1><p>{t('Send internal announcements and review delivery history.')}</p></div>
      <Link className="secondary-button" to="/notifications">{t('My notifications')}</Link></header>
    {!permitted ? <p role="status">{t('Administrator authority is required.')}</p> : <>
      {error && <p className="module-error" role="alert">{localError(error)}</p>}
      {notice !== '' && <p className="workspace-success" role="status">{plural('notificationDelivered',notice,{one:'Notification delivered to {count} recipient.',other:'Notification delivered to {count} recipients.'})}</p>}
      <div className="phase-e-notification-layout">
        <section className="panel"><h2>{t('Compose notification')}</h2>
          <form onSubmit={review}><fieldset disabled={busy || !options}>
            <label>{t('Title')}<input required maxLength={120} value={draft.title} onChange={event => update({ title: event.target.value })} /></label>
            <label>{t('Message')}<textarea required maxLength={1000} rows={4} value={draft.message}
              onChange={event => update({ message: event.target.value })} /></label>
            <label>{t('Priority')}<select value={draft.priority} onChange={event => update({ priority: event.target.value })}>
              <option value="NORMAL">{t('Normal')}</option><option value="HIGH">{t('High')}</option>
            </select></label>
            {!options && !error && <p role="status">{t('Loading audience options…')}</p>}
            <label className="phase-e-check"><input type="checkbox" checked={draft.audience.all}
              onChange={event => update({ audience: { ...draft.audience, all: event.target.checked } })} /> {t('All active users')}</label>
            {!draft.audience.all && options && ['users', 'roles', 'warehouses'].map(key => <label key={key}>{t(key[0].toUpperCase() + key.slice(1))}
              <select multiple value={draft.audience[key]} onChange={event => update({ audience: { ...draft.audience, [key]: selected(event) } })}>
                {options[key].map(row => <option key={row.id} value={key === 'roles' ? row.name : row.id}>
                  {key==='roles'?role(row.name):row.fullName || row.name}</option>)}
              </select></label>)}
            <button className="primary-button" type="submit">{t('Preview recipients')}</button>
          </fieldset></form>
        </section>
        <section className="panel">
          <h2>{t('Recipient preview')}</h2>
          {preview ? <>
            <p role="status">{t('{count} distinct active recipients',{count:number(preview.recipients.length)})}</p>
            <ul className="phase-e-recipient-list">{preview.recipients.map(row => <li key={row.id}>{row.name}</li>)}</ul>
            <button className="primary-button" disabled={busy || !preview.recipients.length} onClick={send}>{t('Confirm and send')}</button>
          </> : <p>{t('Preview the audience before confirming delivery.')}</p>}
        </section>
      </div>
      <section className="panel"><h2>{t('Delivery history')}</h2>
        {!history && !error && <p role="status">{t('Loading delivery history…')}</p>}
        {history?.length === 0 && <p>{t('No announcements sent.')}</p>}
        {!!history?.length && <div className="table-scroll" tabIndex={0} role="region" aria-label={t('Delivery history')}>
          <table className="data-table"><thead><tr>{['Title', 'Sender', 'Sent', 'Priority', 'Recipients'].map(value =>
            <th key={value} scope="col">{t(value)}</th>)}</tr></thead><tbody>
            {history.map(row => <tr key={row.id}><td>{row.title}</td><td>{row.sender}</td><td>{timestamp(row.createdAt)}</td>
              <td>{status(row.priority)}</td><td><button disabled={busy} className="secondary-button small-button"
                onClick={() => viewRecipients(row)}>{t('View {count}',{count:number(row.recipients)})}</button></td></tr>)}
          </tbody></table>
        </div>}
        {details && <div className="phase-e-delivery"><h3>{details.title}</h3><p>{details.message}</p>
          <ul className="phase-e-recipient-list">{details.deliveries.map(row => <li key={row.id}>{row.name}</li>)}</ul>
          <button className="secondary-button" onClick={() => setDetails(null)}>{t('Close delivery details')}</button></div>}
      </section>
    </>}
  </main>
}
