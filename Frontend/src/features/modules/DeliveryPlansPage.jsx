import { useEffect, useRef, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest } from '../../services/api'

const titles = { create: 'New delivery plan', assign: 'Assign plan', dispatch: 'Dispatch plan',
  complete: 'Complete plan', cancel: 'Cancel plan', stop: 'Update stop', view: 'Delivery plan' }

export function DeliveryPlansPage() {
  const user = useOutletContext()
  const roles = user?.roles || []
  const coordinator = roles.includes('DELIVERY')
  const manager = roles.includes('MANAGER')
  const allowed = coordinator || manager || roles.some(role => ['WAREHOUSE', 'FINANCE'].includes(role))
  const [plans, setPlans] = useState(null)
  const [options, setOptions] = useState(null)
  const [selection, setSelection] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [revision, setRevision] = useState(0)

  useEffect(() => {
    if (!allowed) return
    const request = new AbortController()
    apiRequest('/delivery-plans', { signal: request.signal })
      .then(result => { if (!request.signal.aborted) setPlans(result) })
      .catch(cause => { if (!request.signal.aborted) setError(cause.message) })
    return () => request.abort()
  }, [allowed, revision])

  useEffect(() => {
    if (selection?.action !== 'create') return
    let active = true
    async function loadOrders() {
      const result = []
      for (let page = 0; active; page += 1) {
        const batch = await apiRequest(`/sales-orders?fulfilmentQueue=true&page=${page}&size=100`)
        result.push(...batch.filter(order => order.status === 'FULFILLED'))
        if (batch.length < 100) break
      }
      return result
    }
    Promise.all([apiRequest('/vehicles'), apiRequest('/delivery-plans/drivers'), loadOrders()])
      .then(([vehicles, drivers, orders]) => {
        if (active) setOptions({ vehicles: vehicles.filter(vehicle => vehicle.active), drivers, orders })
      }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [selection])

  function open(action, plan, stop) {
    setError('')
    setNotice('')
    setSelection({ action, plan, stop })
  }

  return <div className="page-enter">
    <div className="page-heading"><div><h1>Delivery Plans</h1><p>Assign drivers and vehicles, then dispatch and record delivery outcomes.</p></div>
      {coordinator && <button className="primary-button" onClick={() => open('create')}>New delivery plan</button>}</div>
    {allowed ? <section className="panel module-panel">
      {error && <p role="alert" className="module-error">{error}</p>}
      {notice && <p role="status" className="procurement-success">{notice}</p>}
      <div className="table-scroll"><table className="data-table">
        <thead><tr>{['Plan', 'Date', 'Vehicle', 'Driver', 'Stops', 'Status', 'Actions'].map(label =>
          <th key={label} scope="col">{label}</th>)}</tr></thead>
        <tbody>{plans?.length ? plans.map(plan => <tr key={plan.id}>
          <td>{plan.number}</td><td>{plan.plannedDate}</td><td>{plan.registration || '—'}</td>
          <td>{plan.driverName || '—'}</td><td>{plan.stops.length}</td><td>{plan.status}</td>
          <td><div className="toolbar-actions">
            <button className="secondary-button small-button" onClick={() => open('view', plan)}>View</button>
            {coordinator && plan.status === 'PLANNED' &&
              <button className="secondary-button small-button" onClick={() => open('assign', plan)}>Assign</button>}
            {(coordinator || manager) && plan.status === 'ASSIGNED' &&
              <button className="secondary-button small-button" onClick={() => open('dispatch', plan)}>Dispatch</button>}
            {coordinator && ['PLANNED', 'ASSIGNED'].includes(plan.status) &&
              <button className="secondary-button small-button" onClick={() => open('cancel', plan)}>Cancel</button>}
            {coordinator && plan.status === 'DISPATCHED' && plan.stops.every(stop => stop.status !== 'PENDING') &&
              <button className="secondary-button small-button" onClick={() => open('complete', plan)}>Complete</button>}
          </div></td>
        </tr>) : <tr><td colSpan={7} className="empty-cell">
          {error ? 'Unable to load delivery plans.' : plans ? 'No delivery plans found.' : 'Loading delivery plans…'}
        </td></tr>}</tbody>
      </table></div>
    </section> : <p role="status">Your role does not have access to delivery plans.</p>}
    {selection && <PlanDialog {...selection} options={options} optionsError={error} manager={manager}
      assignedDriver={coordinator && selection.plan?.driverId === user.id}
      openStop={stop => open('stop', selection.plan, stop)} onClose={() => setSelection(null)} onSaved={plan => {
        setSelection(null)
        setNotice(`${plan.number} · ${plan.status.toLowerCase()}`)
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function PlanDialog({ action, plan, stop, options, optionsError, manager, assignedDriver, openStop, onClose, onSaved }) {
  const dialog = useRef(null)
  const [sequence, setSequence] = useState([])
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')
  const viewing = action === 'view'
  const creating = action === 'create'

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    return () => { if (element.open) element.close() }
  }, [])

  function move(index, offset) {
    setSequence(current => {
      const moved = [...current]
      ;[moved[index], moved[index + offset]] = [moved[index + offset], moved[index]]
      return moved
    })
  }

  async function submit(event) {
    event.preventDefault()
    if (viewing) return
    setError('')
    const fields = Object.fromEntries(new FormData(event.currentTarget))
    let path = `/delivery-plans/${plan?.id}/${action}`
    let method = 'POST'
    let body
    if (creating) { path = '/delivery-plans'; body = { ...fields, orderIds: sequence.map(order => order.id) } }
    if (action === 'dispatch' && manager) body = { overrideReason: fields.overrideReason }
    if (action === 'complete') body = { deliveryCost: fields.deliveryCost || null }
    if (action === 'stop') {
      path = `/delivery-plans/${plan.id}/stops/${stop.id}`
      method = 'PATCH'
      body = { result: fields.result, proofReference: fields.proofReference?.trim() || null }
    }
    setSaving(true)
    try { onSaved(await apiRequest(path, { method, body: body && JSON.stringify(body) })) }
    catch (cause) { setError(cause.message) }
    finally { setSaving(false) }
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="delivery-plan-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={submit}>
      <div className="modal-head"><h2 id="delivery-plan-title">{titles[action]}{plan && ` · ${plan.number}`}</h2></div>
      {creating && !options && <p role={optionsError ? 'alert' : 'status'}>{optionsError || 'Loading planning options…'}</p>}
      {creating && options && <>
        <div className="modal-fields">
          <label>Planned date<input type="date" name="plannedDate" required /></label>
          <label>Vehicle<select name="vehicleId" required><option value="">Select…</option>
            {options.vehicles.map(vehicle => <option key={vehicle.id} value={vehicle.id}>{vehicle.registrationNumber}</option>)}
          </select></label>
          <label>Driver<select name="driverId" required><option value="">Select…</option>
            {options.drivers.map(driver => <option key={driver.id} value={driver.id}>{driver.name}</option>)}
          </select></label>
          <label>Add fulfilled order<select value="" onChange={event => {
            const order = options.orders.find(item => item.id === event.target.value)
            if (order) setSequence(current => [...current, order])
          }}>
            <option value="">Select…</option>
            {options.orders.filter(order => !sequence.some(selected => selected.id === order.id)).map(order =>
              <option key={order.id} value={order.id}>{order.orderNumber}</option>)}
          </select></label>
        </div>
        <ol className="procurement-items">{sequence.map((order, index) => <li key={order.id}>
          <strong>{index + 1}. {order.orderNumber}</strong><div className="toolbar-actions">
            <button type="button" disabled={index === 0} onClick={() => move(index, -1)}>Move up</button>
            <button type="button" disabled={index === sequence.length - 1} onClick={() => move(index, 1)}>Move down</button>
            <button type="button" onClick={() => setSequence(current => current.filter(item => item.id !== order.id))}>Remove</button>
          </div>
        </li>)}</ol>
      </>}
      {viewing && <ol className="procurement-items">{plan.stops.map(item => <li key={item.id}>
        <strong>{item.sequence}. {item.address || 'Address unavailable'}</strong>
        <span>{item.status} · {item.loadKg == null ? 'Load unknown' : `${item.loadKg} kg`}{item.proofReference && ` · ${item.proofReference}`}</span>
        {assignedDriver && plan.status === 'DISPATCHED' && item.status === 'PENDING' &&
          <button type="button" className="secondary-button" onClick={() => openStop(item)}>Update stop</button>}
      </li>)}</ol>}
      {action === 'dispatch' && manager && <div className="modal-fields">
        <label>Capacity override reason<input name="overrideReason" maxLength={1000} /></label>
      </div>}
      {action === 'stop' && <div className="modal-fields">
        <label>Result<select name="result"><option value="DELIVERED">Delivered</option><option value="FAILED">Failed</option></select></label>
        <label>Proof reference<input name="proofReference" maxLength={180} /></label>
      </div>}
      {action === 'complete' && <div className="modal-fields">
        <label>Recorded delivery cost (EGP)<input type="number" name="deliveryCost" min="0" step="0.01" /></label>
      </div>}
      {error && <p className="error-text" role="alert">{error}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" onClick={onClose} disabled={saving}>Close</button>
        {!viewing && <button className="primary-button" disabled={saving || (creating && !sequence.length)}>
          {saving ? 'Saving…' : creating ? 'Save plan' : titles[action]}</button>}
      </div>
    </form>
  </dialog>
}
