import { useI18n } from '../../i18n/LocaleProvider'
import { riskFromWhatIf } from '../optimization/riskInputs'
import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { apiRequest } from '../../services/api'
import './businessSimulation.css'

const type = 'BUSINESS_SIMULATION_V2'
const endpoint = '/scenarios/simulation'
const forecastOptions = '/inventory/forecast/options'
const layout = {
  SALES: {
    label: 'Sales and profitability', sources: [['MANUAL', 'Manual assumptions'], ['RECORDED_SALES', 'Issued sales lines']],
    inputs: [['quantity','Sales quantity'], ['price','Selling price (EGP/unit)'], ['discount','Discount (%)'],
      ['unitCost','Product cost (EGP/unit)'], ['variableCost','Variable operating cost (EGP/unit)'], ['fixedCost','Fixed costs (EGP)']],
    relative: [['priceChange','Selling price change (%)'], ['demandChange','Sales quantity change (%)'], ['costChange','Product cost change (%)']],
    objectives: ['Gross contribution', 'Revenue', 'Scenario operating profit', 'Contribution margin', 'Break-even quantity'],
  },
  INVENTORY: {
    label: 'Inventory and procurement', sources: [['MANUAL', 'Manual assumptions'], ['FORECAST', 'Demand Forecasting V2']],
    inputs: [['demand','Horizon demand'], ['days','Horizon (days)'], ['available','Available stock'],
      ['purchaseQty','Purchase quantity'], ['unitCost','Product cost (EGP/unit)'], ['orderCost','Ordering cost (EGP/order)'],
      ['holdingCost','Annual holding cost (EGP/unit)'], ['leadDays','Lead time (days)'], ['price','Selling price (EGP/unit)'], ['discount','Discount (%)']],
    relative: [['demandChange','Demand change (%)'], ['costChange','Supplier unit cost change (%)']],
    objectives: ['Projected shortage','Coverage days','Purchase spend','EOQ annual relevant cost','Demand-value contribution'],
  },
  FINANCE: {
    label: 'Financial scenarios', sources: [['MANUAL', 'Manual assumptions']],
    inputs: [['amount','Nominal invoice amount (EGP)'], ['discount','Discount (%)'],
      ['collectionDays','Collection after (days)'], ['rate','Effective annual discount rate (%)']],
    relative: [], objectives: ['Present value','Nominal collection','Collection days'],
  },
}
const directions = {
  'Projected shortage': 'MINIMIZE', 'Purchase spend': 'MINIMIZE', 'EOQ annual relevant cost': 'MINIMIZE',
  'Break-even quantity': 'MINIMIZE', 'Collection days': 'MINIMIZE',
}
const comparisonFields = new Set(['quantity', 'price', 'unitCost', 'discount'])
const integerFields = new Set(['days', 'leadDays', 'collectionDays'])
const required = { SALES: ['quantity','price'], INVENTORY: ['demand','days'], FINANCE: ['amount','collectionDays','rate'] }
const today = () => new Intl.DateTimeFormat('en-CA',{ timeZone:'Africa/Cairo', year:'numeric', month:'2-digit', day:'2-digit' }).format(new Date())
const blank = mode => ({
  mode, origin:{ source:'MANUAL', from:today(), to:today(), frequency:'DAILY', horizon:30 },
  baseline:{}, alternatives:[{ name:'Alternative 1',values:{} }],
  objective:{ metric:layout[mode].objectives[0], direction:directions[layout[mode].objectives[0]] || 'MAXIMIZE' },
})
const clean = values => Object.fromEntries(Object.entries(values).filter(([, value]) => value !== '' && value != null)
  .map(([field,value]) => [field, Number(value)]))
const axis = (field, values) => ({ field, values:values.split(',').filter(value => value.trim() !== '').map(Number) })
const fingerprintOf = value => JSON.stringify(value, (_, entry) => entry && typeof entry === 'object' && !Array.isArray(entry)
  ? Object.fromEntries(Object.keys(entry).sort().map(key => [key,entry[key]])) : entry)

function NumberFields({ fields, values, update, mandatory = [], hint }) {
  const {t:bt}=useI18n('biSuite')
  return <div className="sim-fields">
    {fields.map(([field,label]) => <label key={field}>{bt(label)}
      <input name={field} type="number" step={integerFields.has(field) ? '1':'0.0001'}
        min={field.endsWith('Change') ? -100 : field === 'days' ? 1 : 0}
        value={values[field] ?? ''} required={mandatory.includes(field)}
        placeholder={bt(hint)} onChange={event => update(field,event.target.value)}/>
    </label>)}
  </div>
}

function BaselineSetup({ config, setConfig, options }) {
  const {t:bt}=useI18n('biSuite')
  const spec = layout[config.mode]
  const origin = config.origin
  const baseline = config.baseline
  const source = origin.source
  const fromForecast = source === 'FORECAST'
  const imported = source !== 'MANUAL'
  const excluded = fromForecast ? ['demand','days','available'] : imported ? ['quantity','price','unitCost','discount'] : []
  const setOrigin = (field,value) => setConfig(current => ({...current,origin:{...current.origin,[field]:value}}))
  return <section className="sim-card">
    <h2>{bt("Baseline")}</h2>
    <div className="sim-fields">
      <label>{bt("Baseline source")}<select value={source} onChange={event => {
        const next = event.target.value
        const cutoff = next === 'FORECAST' && options?.latestHistoryDate ? options.latestHistoryDate : today()
        const first = new Date(cutoff+'T00:00:00Z')
        first.setUTCDate(first.getUTCDate() - 89)
        setConfig(current => ({...current, baseline:{}, origin:{ ...blank(current.mode).origin, source:next,
          from:first.toISOString().slice(0,10), to:cutoff }}))
      }}>{spec.sources.map(([key,label]) => <option key={key} value={key}>{bt(label)}</option>)}</select></label>
      {imported && <>
        <label>{bt("Product")}<select required value={origin.productId || ''} onChange={event => setOrigin('productId',event.target.value)}>
          <option value="">{bt("Choose product")}</option>
          {options?.products.map(p => <option key={p.id} value={p.id}>{p.sku} · {p.name}</option>)}
        </select></label>
        <label>{bt("Warehouse")}<select required={fromForecast} value={origin.warehouseId || ''} onChange={event => setOrigin('warehouseId',event.target.value)}>
          <option value="">{fromForecast ? bt("Choose warehouse") : bt("All authorized sites")}</option>
          {options?.warehouses.map(w => <option key={w.id} value={w.id}>{w.name}</option>)}
        </select></label>
      </>}
      {(imported || config.mode === 'FINANCE') && <label>{config.mode === 'FINANCE' ? bt("Valuation date") : bt("Period from")}
        <input type="date" required value={origin.from} onChange={event => setOrigin('from',event.target.value)}/></label>}
      {imported && <label>{bt("Period through")}<input type="date" required min={origin.from}
        max={fromForecast ? options?.latestHistoryDate : undefined} value={origin.to} onChange={event => setOrigin('to',event.target.value)}/></label>}
      {fromForecast && <>
        <label>{bt("Frequency")}<select value={origin.frequency} onChange={event => setOrigin('frequency',event.target.value)}>
          <option value="DAILY">{bt("Daily")}</option><option value="WEEKLY">{bt("Weekly")}</option>
        </select></label>
        <label>{bt("Forecast horizon")}<select value={origin.horizon} onChange={event => setOrigin('horizon',Number(event.target.value))}>
          {[7,30,90].map(value => <option key={value} value={value}>{value}{" "+bt("days")}</option>)}
        </select></label>
      </>}
    </div>
    {imported && !options && <p role="status">{bt("Loading authorized products and warehouses…")}</p>}
    <NumberFields fields={spec.inputs.filter(([key]) => !excluded.includes(key))} values={baseline}
      mandatory={required[config.mode].filter(key => !excluded.includes(key))}
      hint="Unavailable" update={(field,value) => setConfig(current => ({...current,baseline:{...current.baseline,[field]:value}}))}/>
  </section>
}

function Alternatives({ config, setConfig }) {
  const {t:bt}=useI18n('biSuite')
  const spec = layout[config.mode]
  function update(index, data) {
    setConfig(current => ({ ...current, alternatives:current.alternatives.map((item,position) => position === index ? {...item,...data} : item) }))
  }
  return <section className="sim-card">
    <div className="sim-heading"><h2>{bt("Alternatives")}</h2>
      <button className="secondary-button" type="button" disabled={config.alternatives.length >= 5}
        onClick={() => setConfig(current => ({...current, alternatives:[...current.alternatives,
          {name:'Alternative '+(current.alternatives.length + 1),values:{}}]}))}>{bt("Add alternative")}</button>
    </div>
    <p>{bt("Blank alternative assumptions inherit the baseline. Enter either an absolute value or a relative change for each measure.")}</p>
    {config.alternatives.map((alternative,index) => <details key={index} open={index === 0 || undefined}>
      <summary>{alternative.name || bt("Unnamed alternative")}</summary>
      <div className="sim-fields">
        <label>{bt("Alternative name")}<input maxLength={80} required value={alternative.name}
          onChange={event => update(index,{name:event.target.value})}/></label>
        {config.alternatives.length > 1 && <button type="button" className="secondary-button"
          onClick={() => setConfig(current => ({...current, alternatives:current.alternatives.filter((_,position) => position !== index)}))}>{bt("Remove alternative")}</button>}
      </div>
      <NumberFields fields={[...spec.inputs.filter(([key]) => key !== 'days' && key !== 'available'), ...spec.relative]}
        hint="Use baseline" values={alternative.values} update={(field,value) => update(index,{values:{...alternative.values,[field]:value}})}/>
    </details>)}
  </section>
}

function SensitivitySetup({ state, update, alternatives }) {
  const {t:bt}=useI18n('biSuite')
  return <details className="sim-card">
    <summary>{bt("Sensitivity analysis")}</summary>
    <p>{bt("Enter up to seven comma-separated values per input to test the selected objective.")}</p>
    <div className="sim-fields">
      <label>{bt("Test alternative")}<select value={state.alternative} onChange={event => update({...state,alternative:Number(event.target.value)})}>
        {alternatives.map((alternative,index) => <option key={index} value={index}>{alternative.name}</option>)}
      </select></label>
      {[['x','First input'], ['y','Second input']].map(([key,label]) => <div key={key} className="sim-field-pair">
        <label>{bt(label)}<select value={state[key]} onChange={event => update({...state,[key]:event.target.value})}>
          <option value="">{bt("None")}</option>
          {layout.SALES.inputs.filter(([field]) => comparisonFields.has(field)).map(([field,title]) =>
            <option key={field} value={field}>{bt(title)}</option>)}
        </select></label>
        {state[key] && <label>{bt(label)}{" "+bt("values")}<input value={state[key+'Values']}
          onChange={event => update({...state,[key+'Values']:event.target.value})}/></label>}
      </div>)}
    </div>
  </details>
}

function SensitivityGrid({ grid, direction }) {
  const {t:bt}=useI18n('biSuite')
  const {number}=useI18n('analytics')
  const format=value=>number(value,{maximumFractionDigits:4})
  const rows = [...new Set(grid.cells.map(cell => cell.y))]
  const columns = [...new Set(grid.cells.map(cell => cell.x))]
  const values = grid.cells.filter(cell => cell.value != null).map(cell => cell.value)
  const low = Math.min(...values), high = Math.max(...values)
  const best = values.length ? (direction === 'MAXIMIZE' ? high : low) : null
  const strength = value => {
    if (value == null) return undefined
    const range = high === low ? 1 : (direction === 'MAXIMIZE' ? value - low : high - value)/(high - low)
    return {backgroundColor:`rgb(49 93 135 / ${.04 + range * .15})`}
  }
  const label = key => layout.SALES.inputs.find(item => item[0] === key)?.[1]
  return <section className="sim-card"><h2>{bt("Sensitivity results")}</h2>
    <p>{label(grid.x)}{grid.y ? ' × '+label(grid.y) : ''}{bt(". Best observed cells are marked.")}</p>
    <div className="table-scroll" tabIndex={0} role="region" aria-label={bt("Sensitivity results")}>
      <table className="data-table"><thead><tr><th scope="col">{grid.y ? label(grid.y) : bt("Objective")}</th>
        {columns.map(column => <th key={column} scope="col">{format(column)}</th>)}</tr></thead>
        <tbody>{rows.map(row => <tr key={row ?? 'single'}><th scope="row">{row == null ? bt("Result") : format(row)}</th>
          {columns.map(column => {
            const value = grid.cells.find(cell => cell.x === column && cell.y === row)?.value
            return <td key={column} style={strength(value)} className={value != null && value === best ? 'sim-best':''}>
              {format(value)}{value != null && value === best && <small>{" "+bt("Best")}</small>}</td>
          })}
        </tr>)}</tbody>
      </table>
    </div>
  </section>
}

function Results({ result, savedName }) {
  const {t:bt}=useI18n('biSuite')
  const {number}=useI18n('analytics')
  const format=value=>number(value,{maximumFractionDigits:4})
  const first = result.alternatives[0]
  const objective = result.objective.metric
  const baseline = first.metrics.find(metric => metric.name === objective)
  const data = [{ name:'Baseline', value:baseline.baselineValue }, ...result.ranking.map(rank => ({name:rank.name,value:rank.value}))]
  const breakEven = first.metrics.find(metric => metric.name === 'Break-even quantity')?.proposedValue
  const units = first.metrics.find(metric => metric.name === 'Units sold')?.proposedValue
  return <>
    <section className="sim-card sim-results" aria-label={bt("Scenario comparison")}>
      <div className="sim-heading"><div><h2>{savedName || bt("Scenario comparison")}</h2>
        <p>{result.objective.direction === 'MAXIMIZE' ? bt("Maximize") : bt("Minimize")} {bt(objective).toLowerCase()}</p></div></div>
      {result.evidence.confidence && <p className="sim-confidence" role="status">{" "+bt("Forecast source ·")+" "}{result.evidence.model || bt("Model unavailable")} · {result.evidence.status} · {result.evidence.confidence}
        {result.evidence.forecastFrom && <> · {result.evidence.forecastFrom}{" "+bt("to")+" "}{result.evidence.forecastTo}</>}
      </p>}
      <div className="sim-kpis">{data.map((point,index) => <article key={index}>
        <span>{index===0?bt(point.name):point.name}</span><strong>{format(point.value)}</strong>
        <small>{baseline.unit}{index > 0 && ' · '+result.ranking[index-1].outcome.toLowerCase()}</small>
      </article>)}</div>
      {data.some(item => item.value != null) && <div className="sim-chart" role="img" aria-label={'Comparison chart for '+objective}>
        <ResponsiveContainer width="100%" height="100%"><BarChart data={data}>
          <CartesianGrid vertical={false} stroke="#e3ebf2"/><XAxis dataKey="name" tick={{fontSize:11}}/>
          <YAxis tick={{fontSize:11}} width={68}/><Tooltip formatter={format}/>
          <Bar dataKey="value" name={bt(objective)} fill="#315d87" isAnimationActive={false}/>
        </BarChart></ResponsiveContainer>
      </div>}
      {breakEven != null && units != null && <div className="sim-break-even">
        <span>{first.name} · {format(units)}{" "+bt("planned units ·")+" "}{format(breakEven)}{" "+bt("break-even units")}</span>
        <meter aria-label={bt("Planned units relative to break-even")} min="0" max={Math.max(breakEven,units,1)}
          optimum={Math.max(breakEven,units,1)} low={breakEven} value={units}/>
      </div>}
      <div className="table-scroll" role="region" tabIndex={0} aria-label={bt("Scenario comparison table")}>
        <table className="data-table sim-comparison"><thead><tr>
          <th scope="col">{bt("Measure")}</th><th scope="col">{bt("Baseline")}</th>
          {result.alternatives.map(item => <th key={item.name} scope="col">{item.name}</th>)}
        </tr></thead><tbody>{first.metrics.map((metric,index) => <tr key={metric.name}>
          <th scope="row">{bt(metric.name)}<small>{bt(metric.unit)}</small></th>
          <td>{format(metric.baselineValue)}</td>
          {result.alternatives.map(item => {
            const line = item.metrics[index]
            return <td key={item.name}>{format(line.proposedValue)}
              {line.absoluteDelta != null && <small>Δ {format(line.absoluteDelta)} · {line.percentageDelta == null ? bt("percentage unavailable") : format(line.percentageDelta)+'%'}</small>}
            </td>
          })}
        </tr>)}</tbody></table>
      </div>
      <details><summary>{bt("Formulas and assumptions")}</summary>
        <ul>{result.formulas.map(text => <li key={text}>{text}</li>)}</ul>
        <ul>{result.warnings.map((text,index) => <li key={index}>{text}</li>)}</ul>
      </details>
      {result.mode==='INVENTORY'&&first.metrics.find(metric=>metric.name==='Annualized demand')?.proposedValue>0&&
        <Link className="secondary-button" to="/operations-research?type=EOQ" state={{decision:{
          annualDemand:first.metrics.find(metric=>metric.name==='Annualized demand').proposedValue,
          unit:result.unit,label:'Hypothetical What-If alternative · '+first.name}}}>{bt("Review hypothetical demand in Decision Intelligence")}</Link>}
      {result.mode==='INVENTORY'&&first.metrics.find(metric=>metric.name==='Annualized demand')?.proposedValue>0&&
        <Link className="secondary-button" to="/operations-research?procurement=eoq" state={{procurementAssumption:{
          annualDemand:first.metrics.find(metric=>metric.name==='Annualized demand').proposedValue,
          label:first.name+' · '+result.unit}}}>{bt("Evaluate constrained EOQ")}</Link>}
    </section>
    {result.sensitivity && <SensitivityGrid grid={result.sensitivity} direction={result.objective.direction}/>}
    <Link className="secondary-button" to="/operations-research?resource=strategies&compare=capacity">{bt("Compare decision strategies with capacity constraints")}</Link>
    <Link className="secondary-button" to="/operations-research?risk=stress" state={result.mode==='INVENTORY'?{riskContext:{label:'Hypothetical What-If demand alternatives with baseline stock held fixed. Confirm the horizon.',plan:riskFromWhatIf(result)}}:undefined}>{bt("Stress-test a business decision")}</Link>
  </>
}

const emptySensitivity = { alternative:0,x:'',y:'',xValues:'',yValues:'' }
const method = body => ({ method:'POST', body:JSON.stringify(body) })

export function BusinessSimulationPage() {
  const {t:bt}=useI18n('biSuite')
  const [config,setConfig] = useState(() => blank('SALES'))
  const [sensitivity,setSensitivity] = useState(emptySensitivity)
  const [options,setOptions] = useState(null)
  const [saved,setSaved] = useState(null)
  const [response,setResponse] = useState(null)
  const [name,setName] = useState('')
  const [error,setError] = useState('')
  const [busy,setBusy] = useState(false)
  const [revision,setRevision] = useState(0)
  const mode = config.mode
  const spec = layout[mode]
  const request = {
    ...config, origin:{ ...config.origin, productId:config.origin.productId || null, warehouseId:config.origin.warehouseId || null },
    baseline:clean(config.baseline), alternatives:config.alternatives.map(item => ({...item,values:clean(item.values)})),
    sensitivity:mode === 'SALES' && sensitivity.x ? { alternative:Math.min(sensitivity.alternative,config.alternatives.length-1),
      x:axis(sensitivity.x,sensitivity.xValues), y:sensitivity.y ? axis(sensitivity.y,sensitivity.yValues) : null } : null,
  }
  const fingerprint = fingerprintOf(request)
  const current = response?.fingerprint === fingerprint ? response : null

  useEffect(() => {
    const controller = new AbortController()
    apiRequest(forecastOptions,{signal:controller.signal}).then(setOptions)
      .catch(cause => { if (!controller.signal.aborted) setError(cause.message) })
    return () => controller.abort()
  },[])
  useEffect(() => {
    const controller = new AbortController()
    apiRequest('/scenarios',{signal:controller.signal}).then(rows => setSaved(rows.filter(row => row.scenarioType === type)))
      .catch(cause => { if (!controller.signal.aborted) setError(cause.message) })
    return () => controller.abort()
  },[revision])

  async function submit(event) {
    event.preventDefault()
    const save = event.nativeEvent.submitter?.value === 'save'
    if (save && !name.trim()) { setError('Enter a comparison name before saving.'); return }
    if (request.sensitivity && [request.sensitivity.x, request.sensitivity.y].some(item => item?.values.some(value => !Number.isFinite(value)))) {
      setError('Sensitivity inputs must be comma-separated numbers.'); return
    }
    setError('')
    setBusy(true)
    try {
      const result = await apiRequest(endpoint+(save ? '/save' : ''),method(save ? {name,request} : request))
      setResponse({ fingerprint, result:save ? result.baselineSnapshot : result, name:save ? result.name : '' })
      if (save) setRevision(value => value + 1)
    } catch (cause) { setError(cause.message) }
    finally { setBusy(false) }
  }

  async function open(id) {
    setBusy(true)
    setError('')
    try {
      const item = await apiRequest('/scenarios/'+id)
      const { sensitivity: grid, ...savedConfig } = item.inputs
      setConfig(savedConfig)
      setSensitivity(grid ? { alternative:grid.alternative, x:grid.x.field, xValues:grid.x.values.join(','),
        y:grid.y?.field || '', yValues:grid.y?.values.join(',') || '' } : emptySensitivity)
      setName(item.name)
      // Reloaded PostgreSQL JSON can reorder keys. Compare normalized requests after reopening.
      setResponse({ fingerprint:fingerprintOf({ ...savedConfig, origin:{ ...savedConfig.origin,
        productId:savedConfig.origin.productId || null, warehouseId:savedConfig.origin.warehouseId || null },
        sensitivity:grid ?? null }), result:item.baselineSnapshot, name:item.name })
    } catch (cause) { setError(cause.message) }
    finally { setBusy(false) }
  }

  return <div className="sim-workspace">
    <nav className="sim-tabs" aria-label={bt("Simulation area")}>{Object.entries(layout).map(([key,area]) => <button key={key}
      type="button" className={mode === key ? 'primary-button' : 'secondary-button'} aria-pressed={mode === key}
      disabled={busy} onClick={() => {setConfig(blank(key));setSensitivity(emptySensitivity);setResponse(null);setError('')}}>{bt(area.label)}</button>)}</nav>
    <form className="sim-form" onSubmit={submit}>
      <fieldset disabled={busy} className="sim-configuration">
        <legend>{bt("Scenario setup")}</legend>
        <BaselineSetup {...{config,setConfig,options}}/>
        <Alternatives {...{config,setConfig}}/>
        <section className="sim-card"><h2>{bt("Comparison objective")}</h2><div className="sim-fields">
          <label>{bt("Metric")}<select value={config.objective.metric} onChange={event => {
            const metric = event.target.value
            setConfig(current => ({...current,objective:{metric,direction:directions[metric] || 'MAXIMIZE'}}))
          }}>{spec.objectives.map(metric => <option key={metric} value={metric}>{bt(metric)}</option>)}</select></label>
          <label>{bt("Direction")}<select value={config.objective.direction} onChange={event =>
            setConfig(current => ({...current,objective:{...current.objective,direction:event.target.value}}))}>
            <option value="MAXIMIZE">{bt("Maximize")}</option><option value="MINIMIZE">{bt("Minimize")}</option>
          </select></label>
        </div></section>
        {mode === 'SALES' && <SensitivitySetup state={sensitivity} update={setSensitivity} alternatives={config.alternatives}/>}
        <div className="sim-actions"><button className="primary-button" type="submit" value="compare">{busy ? bt("Calculating…") : bt("Compare scenarios")}</button>
          <label>{bt("Save as")}<input maxLength={180} value={name} onChange={event => setName(event.target.value)}/></label>
          <button className="secondary-button" type="submit" value="save">{bt("Save comparison")}</button>
        </div>
      </fieldset>
    </form>
    {error && <p className="module-error" role="alert">{bt(error)}</p>}
    {response && !current && <p role="status" className="sim-confidence">{bt("Assumptions changed. Compare again to refresh the results.")}</p>}
    {current && <Results result={current.result} savedName={current.name}/>}
    <section className="sim-card"><h2>{bt("Saved comparisons")}</h2>
      {saved == null ? <p role="status">{bt("Loading saved comparisons…")}</p> : saved.length ?
        <div className="sim-saved">{saved.map(row => <button className="secondary-button" disabled={busy} key={row.id}
          onClick={() => open(row.id)}>{row.name}</button>)}</div> : <p>{bt("No comparisons saved.")}</p>}
    </section>
  </div>
}
