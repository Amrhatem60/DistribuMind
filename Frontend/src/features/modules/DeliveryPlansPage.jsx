import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { Link, useOutletContext } from 'react-router-dom'
import { apiRequest } from '../../services/api'
import { ProgressLabel, RouteOverview, StatStrip, WorkflowBadge, WorkspaceToast } from '../../components/WorkspacePrimitives'

const titles = { create: 'New delivery plan', assign: 'Assign plan', dispatch: 'Dispatch plan',
  complete: 'Complete plan', cancel: 'Cancel plan', stop: 'Update stop', view: 'Delivery plan' }
const planStatuses = ['DRAFT','PLANNED','ASSIGNED','DISPATCHED','COMPLETED','CANCELLED']
const pageSize = 50

export function DeliveryPlansPage() {
  const {t:tr,error:localError,date,status:localStatus}=useI18n('operations')
  const user = useOutletContext()
  const roles = user?.roles || []
  const coordinator = roles.some(role=>['DELIVERY_COORDINATOR','SUPER_ADMIN'].includes(role))
  const driver = roles.some(role=>['DELIVERY','SUPER_ADMIN'].includes(role))
  const manager = roles.includes('MANAGER')
  const allowed = coordinator || driver || manager || roles.some(role => ['WAREHOUSE', 'FINANCE', 'SUPER_ADMIN'].includes(role))
  const [plans, setPlans] = useState(null)
  const [options, setOptions] = useState(null)
  const [selection, setSelection] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [revision, setRevision] = useState(0)
  const [status,setStatus] = useState('')
  const [page,setPage] = useState(0)

  useEffect(() => {
    if (!allowed) return
    const request = new AbortController()
    const params = new URLSearchParams({page,size:pageSize})
    if(status) params.set('status',status)
    apiRequest(`/delivery-plans?${params}`, { signal: request.signal })
      .then(result => { if (!request.signal.aborted) setPlans(result) })
      .catch(cause => { if (!request.signal.aborted) setError(cause.message) })
    return () => request.abort()
  }, [allowed, revision, page, status])

  function changePage(nextPage){
    setPlans(null)
    setError('')
    setPage(nextPage)
  }

  useEffect(() => {
    if (selection?.action !== 'create') return
    let active = true
    Promise.all([apiRequest('/vehicles'), apiRequest('/delivery-plans/drivers'), apiRequest('/delivery-plans/ready-shipments')])
      .then(([vehicles, drivers, shipments]) => {
        if (active) setOptions({ vehicles: vehicles.filter(vehicle => vehicle.active), drivers, shipments })
      }).catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [selection])

  function open(action, plan, stop) {
    setError('')
    setNotice('')
    setSelection({ action, plan, stop })
  }

  return <div className="page-enter">
    <div className="page-heading"><div><h1>{tr("Delivery Plans")}</h1><p>{tr("Assign drivers and vehicles, then dispatch and record delivery outcomes.")}</p></div>
      {coordinator && <button className="primary-button" onClick={() => open('create')}>{tr("New delivery plan")}</button>}
      {manager&&<Link className="secondary-button" to="/operations-research?resource=load">{tr("Delivery load recommendation")}</Link>}
      {manager&&<Link className="secondary-button" to="/operations-research?resource=assignment">{tr("Resource assignment planning")}</Link>}
      {manager&&<Link className="secondary-button" to="/operations-research?resource=transport">{tr("Distribution comparison")}</Link>}</div>
    {allowed ? <>
      {plans&&<StatStrip items={[[ 'Plans on this page',plans.length ],['In progress on this page',plans.filter(plan=>['PLANNED','ASSIGNED','DISPATCHED'].includes(plan.status)).length],['Completed on this page',plans.filter(plan=>plan.status==='COMPLETED').length],['Vehicles on active plans on this page',new Set(plans.filter(plan=>plan.vehicleId&&['PLANNED','ASSIGNED','DISPATCHED'].includes(plan.status)).map(plan=>plan.vehicleId)).size]]}/>}
      <section className="panel module-panel">
      <div className="table-toolbar"><label>{tr("Plan status")+" "}<select value={status} onChange={event=>{setStatus(event.target.value);changePage(0)}}><option value="">{tr("All statuses")}</option>{planStatuses.map(value=><option key={value}>{value}</option>)}</select></label></div>
      {error && <p role="alert" className="module-error">{localError(error)}</p>}
      <WorkspaceToast message={notice} onDismiss={()=>setNotice('')}/>
      <div className="table-scroll"><table className="data-table">
        <thead><tr>{['Plan', 'Date', 'Vehicle', 'Driver', 'Stops', 'Status', 'Actions'].map(label =>
          <th key={label} scope="col">{tr(label)}</th>)}</tr></thead>
        <tbody>{plans?.length ? plans.map(plan => <tr key={plan.id}>
          <td>{plan.number}</td><td>{date(plan.plannedDate)}</td><td>{plan.registration || '—'}</td>
          <td>{plan.driverName || '—'}</td><td><ProgressLabel value={plan.stops.filter(stop=>stop.status!=='PENDING').length} total={plan.stops.length}/></td><td><WorkflowBadge value={localStatus(plan.status)}/></td>
          <td><div className="toolbar-actions">
            <button className="secondary-button small-button" onClick={() => open('view', plan)}>{tr("View")}</button>
            {coordinator && plan.status === 'PLANNED' &&
              <button className="secondary-button small-button" onClick={() => open('assign', plan)}>{tr("Assign")}</button>}
            {coordinator && plan.status === 'ASSIGNED' && plan.stops.every(stop => stop.shipmentId) &&
              <button className="secondary-button small-button" onClick={() => open('dispatch', plan)}>{tr("Dispatch")}</button>}
            {coordinator && ['PLANNED', 'ASSIGNED'].includes(plan.status) &&
              <button className="secondary-button small-button" onClick={() => open('cancel', plan)}>{tr("Cancel")}</button>}
            {coordinator && plan.status === 'DISPATCHED' && plan.stops.every(stop => stop.status === 'DELIVERED') &&
              <button className="secondary-button small-button" onClick={() => open('complete', plan)}>{tr("Complete")}</button>}
          </div></td>
        </tr>) : <tr><td colSpan={7} className="empty-cell">
          {error ? tr("Unable to load delivery plans.") : plans ? (status ? tr("No delivery plans match this status.") : tr("No delivery plans found on this page.")) : tr("Loading delivery plans…")}
        </td></tr>}</tbody>
      </table></div>
      <div className="table-footer"><span>{tr("Page")+" "}{page+1}</span><div>
        <button onClick={()=>changePage(page-1)} disabled={page===0||(!plans&&!error)}>{tr("Previous")}</button>
        <button onClick={()=>changePage(page+1)} disabled={plans?.length!==pageSize}>{tr("Next")}</button>
      </div></div>
    </section></> : <p role="status">{tr("Your role does not have access to delivery plans.")}</p>}
    {selection && <PlanDialog {...selection} options={options} optionsError={error}
      assignedDriver={driver && selection.plan?.driverId === user.id}
      openStop={stop => open('stop', selection.plan, stop)} onClose={() => setSelection(null)} onSaved={plan => {
        setSelection(null)
        setNotice(`${plan.number} · ${plan.status.toLowerCase()}`)
        setRevision(value => value + 1)
      }}/>}
  </div>
}

function PlanDialog({ action, plan, stop, options, optionsError, assignedDriver, openStop, onClose, onSaved }) {
  const {t:tr,error:localError}=useI18n('operations')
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
    if (creating) { path = '/delivery-plans'; body = { ...fields, shipmentIds: sequence.map(shipment => shipment.id) } }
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
      <div className="modal-head"><h2 id="delivery-plan-title">{tr(titles[action])}{plan && ` · ${plan.number}`}</h2></div>
      {creating && !options && <p role={optionsError ? 'alert' : 'status'}>{optionsError || tr("Loading planning options…")}</p>}
      {creating && options && <>
        <div className="modal-fields">
          <label>{tr("Planned date")}<input type="date" name="plannedDate" required /></label>
          <label>{tr("Vehicle")}<select name="vehicleId" required><option value="">{tr("Select…")}</option>
            {options.vehicles.map(vehicle => <option key={vehicle.id} value={vehicle.id}>{vehicle.registrationNumber}</option>)}
          </select></label>
          <label>{tr("Driver")}<select name="driverId" required><option value="">{tr("Select…")}</option>
            {options.drivers.map(driver => <option key={driver.id} value={driver.id}>{driver.name}</option>)}
          </select></label>
          <label>{tr("Add packed shipment")}<select value="" onChange={event => {
            const shipment = options.shipments.find(item => item.id === event.target.value)
            if (shipment) setSequence(current => [...current, shipment])
          }}>
            <option value="">{tr("Select…")}</option>
            {options.shipments.filter(shipment => !sequence.some(selected => selected.id === shipment.id)).map(shipment =>
              <option key={shipment.id} value={shipment.id}>{shipment.orderNumber} · {shipment.id.slice(0, 8)}</option>)}
          </select></label>
        </div>
        <ol className="procurement-items">{sequence.map((order, index) => <li key={order.id}>
          <strong>{index + 1}. {order.orderNumber} · {order.id.slice(0, 8)}</strong><div className="toolbar-actions">
            <button type="button" disabled={index === 0} onClick={() => move(index, -1)}>{tr("Move up")}</button>
            <button type="button" disabled={index === sequence.length - 1} onClick={() => move(index, 1)}>{tr("Move down")}</button>
            <button type="button" onClick={() => setSequence(current => current.filter(item => item.id !== order.id))}>{tr("Remove")}</button>
          </div>
        </li>)}</ol>
      </>}
      {viewing && <RouteOverview plan={plan} canUpdate={assignedDriver && plan.stops.every(stop => stop.shipmentId)} onUpdate={openStop}/>}
      {action === 'dispatch' && <p className="procurement-note">{tr("Dispatch checks both vehicle limits and posts the packed quantities as stock issues.")+" "}</p>}
      {action === 'stop' && <div className="modal-fields">
        <label>{tr("Result")}<select name="result"><option value="DELIVERED">{tr("Delivered")}</option><option value="FAILED">{tr("Failed")}</option></select></label>
        <label>{tr("Delivery proof or failure reference")}<input name="proofReference" maxLength={180} required /></label>
      </div>}
      {action === 'complete' && <div className="modal-fields">
        <label>{tr("Recorded delivery cost (EGP)")}<input type="number" name="deliveryCost" min="0" step="0.01" /></label>
      </div>}
      {error && <p className="error-text" role="alert">{localError(error)}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" onClick={onClose} disabled={saving}>{tr("Close")}</button>
        {!viewing && <button className="primary-button" disabled={saving || (creating && !sequence.length)}>
          {saving ? tr("Saving…") : creating ? tr("Save plan") : titles[action]}</button>}
      </div>
    </form>
  </dialog>
}
