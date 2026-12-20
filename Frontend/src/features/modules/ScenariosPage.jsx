import { managesDecisions } from '../../services/capabilities'
import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { useOutletContext } from 'react-router-dom'
import { apiRequest, listAllPages } from '../../services/api'
import { MetricComparison, ResponseSource } from '../../components/WorkspacePrimitives'
import { BusinessSimulationPage } from './BusinessSimulationPage'

const models = {
  NEW_WAREHOUSE: { label: 'New warehouse', fields: [['setupCost', 'Setup cost (EGP)'],
    ['monthlyRent', 'Monthly rent (EGP)'], ['months', 'Months', 1, 120, 1]] },
  PRICE_CHANGE: { label: 'Wholesale price change', fields: [['productId', 'Product', 'products'],
    ['newUnitPrice', 'Proposed unit price (EGP)'], ['volumeChangePercent', 'Assumed volume change (%)', -100, 1000]] },
  LARGER_PURCHASE: { label: 'Larger purchase', fields: [['productId', 'Product', 'products'],
    ['warehouseId', 'Warehouse', 'warehouses'], ['baselineQty', 'Baseline purchase quantity'],
    ['baselineUnitCost', 'Baseline unit cost (EGP)'], ['newQty', 'Proposed purchase quantity'],
    ['newUnitCost', 'Proposed unit cost (EGP)']] },
  ADD_VEHICLES: { label: 'Additional vehicles', fields: [['vehicleCount', 'Vehicles to add', 1, 1000, 1],
    ['vehicleCapacityKg', 'Capacity per vehicle (kg)'], ['monthlyCostPerVehicle', 'Monthly cost per vehicle (EGP)']] },
  INCREASE_CREDIT: { label: 'Customer credit increase', fields: [['customerId', 'Customer', 'customers'],
    ['newCreditLimit', 'Proposed credit limit (EGP)'], ['additionalCreditSales', 'Assumed added credit sales (EGP)']] },
  CHANGE_SUPPLIER: { label: 'Supplier change', fields: [['supplierId', 'Baseline supplier', 'suppliers'],
    ['productId', 'Product', 'products'], ['comparisonQty', 'Comparison quantity'],
    ['newUnitCost', 'Proposed unit cost (EGP)'], ['newLeadDays', 'Proposed lead time (days)', 0, 3650, 1]] },
}
const labelFor = type => models[type]?.label || type

export function ScenariosPage() {
  const {t:bt}=useI18n('biSuite')
  const allowed = managesDecisions(useOutletContext()?.roles || [])
  const [legacy, setLegacy] = useState(false)
  return <div className="page-enter">
    <div className="page-heading"><div><h1>{bt("What-If Analysis")}</h1>
      <p>{bt("Compare operating and financial alternatives against a common baseline.")}</p></div>
      {allowed && <button className="secondary-button" onClick={() => setLegacy(value => !value)}>
        {legacy ? bt("Open scenario comparison") : bt("Open existing scenario models")}</button>}
    </div>
    {allowed ? (legacy ? <LegacyScenarios/> : <BusinessSimulationPage/>)
      : <p role="status">{bt("Your role does not have access to What-If scenarios.")}</p>}
  </div>
}

function LegacyScenarios() {
  const {t:bt,number,date,status,unit,locale,error:localError}=useI18n('biSuite')
  const format=value=>value==null?'—':number(value,{maximumFractionDigits:4})
  const allowed = managesDecisions(useOutletContext()?.roles || [])
  const [rows, setRows] = useState(null)
  const [selected, setSelected] = useState(null)
  const [creating, setCreating] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [revision, setRevision] = useState(0)
  const [language, setLanguage] = useState(locale==='ar-EG'?'ar':'en')

  useEffect(() => {
    if (!allowed) return
    const controller = new AbortController()
    apiRequest('/scenarios', { signal: controller.signal }).then(value => {
      if (!controller.signal.aborted) setRows(value.filter(row => row.scenarioType !== 'BUSINESS_SIMULATION_V2'))
    }).catch(cause => { if (!controller.signal.aborted) setError(cause.message) })
    return () => controller.abort()
  }, [allowed, revision])

  async function load(id, operation) {
    setBusy(true)
    setError('')
    setNotice('')
    try {
      const response = await apiRequest(`/scenarios/${id}${operation ? `/${operation}` : ''}`, operation
        ? { method: 'POST', ...(operation === 'explain' ? { body: JSON.stringify({ responseLanguage: language }) } : {}) } : {})
      setSelected(response)
      if (operation === 'run') setRevision(value => value + 1)
      if (operation === 'explain' && !response.aiSummary) setNotice('The explanation service is temporarily unavailable.')
    } catch (cause) { setError(cause.message) }
    finally { setBusy(false) }
  }

  return <div className="page-enter">
    <div className="page-heading"><div><h2>{bt("Existing scenario models")}</h2></div>
      {allowed && <button className="primary-button" onClick={() => setCreating(true)}>{bt("New scenario")}</button>}</div>
    {allowed ? <>
      {error && <p className="module-error" role="alert">{localError(error)}</p>}
      <section className="panel module-panel">
        <div className="table-scroll"><table className="data-table">
          <thead><tr>{['Scenario', 'Model', 'Status', 'Actions'].map(label => <th key={label} scope="col">{bt(label)}</th>)}</tr></thead>
          <tbody>{rows?.length ? rows.map(row => <tr key={row.id}>
            <td>{row.name}</td><td>{bt(labelFor(row.scenarioType))}</td><td>{status(row.status)}</td>
            <td><button className="secondary-button small-button" disabled={busy} onClick={() => load(row.id)}>{bt("Open")}</button></td>
          </tr>) : <tr><td className="empty-cell" colSpan={4}>
            {error ? bt("Unable to load scenarios.") : rows ? bt("No scenarios saved.") : bt("Loading scenarios…")}
          </td></tr>}</tbody>
        </table></div>
      </section>
      {selected && <section className="panel scenario-results">
        <div className="panel-heading"><div><h2>{selected.name}</h2>
          <p>{bt(labelFor(selected.scenarioType))} · {selected.baselinePeriod}</p></div>
          {!selected.formulaVersion ? <button className="primary-button" disabled={busy}
            onClick={() => load(selected.id, 'run')}>{bt("Calculate")}</button>
            : <div className="toolbar-actions">
              <select aria-label={bt("Explanation language")} value={language} onChange={event => setLanguage(event.target.value)}>
                <option value="en">{bt("English")}</option><option value="ar" lang="ar">العربية</option>
              </select>
              <button className="secondary-button" disabled={busy} onClick={() => load(selected.id, 'explain')}>{" "+bt("Explain results")}</button></div>}</div>
        {selected.metrics.length > 0 && <>
          <MetricComparison items={selected.metrics}/>
          <div className="table-scroll"><table className="data-table">
            <thead><tr>{['Metric', 'Baseline', 'Proposed', 'Change', 'Change (%)'].map(label =>
              <th scope="col" key={label}>{bt(label)}</th>)}</tr></thead>
            <tbody>{selected.metrics.map(metric => <tr key={metric.name}>
              <td>{bt(metric.name)} ({unit(metric.unit)})</td><td>{format(metric.baselineValue)}</td>
              <td>{format(metric.proposedValue)}</td><td>{format(metric.absoluteDelta)}</td>
              <td>{format(metric.percentageDelta)}</td></tr>)}</tbody>
          </table></div>
          <p className="procurement-note">{bt("Formula version")+" "}{selected.formulaVersion}{" "+bt("· Snapshot")+" "}{date(selected.snapshotAt,{dateStyle:'medium',timeStyle:'short'})}</p>
          <ul className="procurement-note">{[...selected.assumptions, ...selected.limitations].map(text => <li key={text}>{bt(text)}</li>)}</ul>
        </>}
        {notice && <p role="status" className="procurement-note">{bt(notice)}</p>}
        {selected.aiSummary && <div className="ai-explanation"><strong>{bt("Scenario explanation")}</strong> <ResponseSource source={selected.aiSummarySource}/><p dir="auto">{selected.aiSummary}</p></div>}
      </section>}
    </> : <p role="status">{bt("Your role does not have access to What-If scenarios.")}</p>}
    {creating && <ScenarioDialog onClose={() => setCreating(false)} onSaved={scenario => {
      setCreating(false)
      setSelected(scenario)
      setRevision(value => value + 1)
      setNotice('')
    }}/>}
  </div>
}

function ScenarioDialog({ onClose, onSaved }) {
  const {t:bt}=useI18n('biSuite')
  const dialog = useRef(null)
  const [type, setType] = useState('NEW_WAREHOUSE')
  const [choices, setChoices] = useState({})
  const [error, setError] = useState('')
  const [saving, setSaving] = useState(false)
  const fields = models[type].fields
  const ready = fields.every(([, , source]) => typeof source !== 'string' || source in choices)
  const to = new Intl.DateTimeFormat('en-CA', { timeZone: 'Africa/Cairo' }).format(new Date())

  useEffect(() => {
    const element = dialog.current
    element.showModal()
    return () => { if (element.open) element.close() }
  }, [])

  useEffect(() => {
    let active = true
    const sources = [...new Set(models[type].fields.map(([, , source]) => source).filter(source => typeof source === 'string'))]
    Promise.all(sources.map(async source => [source, source === 'warehouses'
      ? await apiRequest('/warehouses') : await listAllPages(`/${source}`)]))
      .then(entries => { if (active) setChoices(Object.fromEntries(entries)) })
      .catch(cause => { if (active) setError(cause.message) })
    return () => { active = false }
  }, [type])

  async function save(event) {
    event.preventDefault()
    setSaving(true)
    setError('')
    const form = new FormData(event.currentTarget)
    const inputs = Object.fromEntries(fields.map(([field]) => [field, form.get(field)]))
    try {
      onSaved(await apiRequest('/scenarios', { method: 'POST', body: JSON.stringify({
        name: form.get('name'), scenarioType: type, baselinePeriod: `${form.get('from')}/${form.get('to')}`, inputs,
      }) }))
    } catch (cause) { setError(cause.message) }
    finally { setSaving(false) }
  }

  return <dialog ref={dialog} className="modal procurement-dialog" aria-labelledby="scenario-dialog-title"
    onCancel={event => { event.preventDefault(); if (!saving) onClose() }}>
    <form onSubmit={save}>
      <div className="modal-head"><h2 id="scenario-dialog-title">{bt("New scenario")}</h2></div>
      <div className="modal-fields">
        <label>{bt("Name")}<input name="name" required maxLength={180} /></label>
        <label>{bt("Model")}<select value={type} onChange={event => { setChoices({}); setError(''); setType(event.target.value) }}>
          {Object.entries(models).map(([id, model]) => <option key={id} value={id}>{bt(model.label)}</option>)}
        </select></label>
        <label>{bt("Baseline from")}<input type="date" name="from" defaultValue={`${to.slice(0, 7)}-01`} required /></label>
        <label>{bt("Baseline through")}<input type="date" name="to" defaultValue={to} required /></label>
      </div>
      {!ready && !error && <p role="status" className="procurement-note">{bt("Loading baseline options…")}</p>}
      {ready && <fieldset key={type} className="procurement-line modal-fields"><legend>{bt("Assumptions")}</legend>
        {fields.map(([id, label, lower = 0, upper = 1000000, step = 0.0001]) => <label key={id}>{bt(label)}
          {typeof lower === 'string' ? <select name={id} required><option value="">{bt("Select…")}</option>
            {choices[lower].map(item => <option key={item.id} value={item.id}>{item.name}</option>)}
          </select> : <input name={id} type="number" min={lower} max={upper} step={step} required />}
        </label>)}
      </fieldset>}
      {error && <p role="alert" className="error-text">{bt(error)}</p>}
      <div className="modal-actions">
        <button type="button" className="secondary-button" disabled={saving} onClick={onClose}>{bt("Close")}</button>
        <button className="primary-button" disabled={saving || !ready}>{saving ? bt("Saving…") : bt("Save draft")}</button>
      </div>
    </form>
  </dialog>
}
