import { managesDecisions } from '../../services/capabilities'
import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useLocation, useOutletContext, useSearchParams } from 'react-router-dom'
import { Calculator, FlaskConical, Play } from 'lucide-react'
import { apiRequest } from '../../services/api'
import { MetricComparison, StatStrip } from '../../components/WorkspacePrimitives'
import { AllocationEditor, EoqEditor, Field, LinearEditor } from './Editors'
import { InventoryImport } from './InventoryImport'
import { AdvancedProcurementPage } from './AdvancedProcurementPage'
import { ResourcePlanningPage } from './ResourcePlanningPage'
import { RiskPlanningPage } from './RiskPlanningPage'
import { demoScenario, emptyScenario, models, solvePayload } from './scenarios'
import './optimization.css'

const statuses = {
  OPTIMAL: ['Optimal', 'success'], FEASIBLE: ['Feasible', 'warning'], INFEASIBLE: ['Infeasible', 'danger'],
  UNBOUNDED: ['Unbounded', 'warning'], NO_SOLUTION: ['Unverified', 'warning'],
}
const objectives = {
  LINEAR: 'Optimize sales contribution', TRANSPORTATION: 'Minimize transportation costs',
  WAREHOUSE: 'Allocate available inventory', RESOURCE: 'Allocate limited resources', EOQ: 'Optimize purchasing quantities',
}

export function OptimizationPage() {
  const {t:bt}=useI18n('biSuite')
  const roles = useOutletContext()?.roles || []
  const allowed = roles.some(role => ['MANAGER', 'ADMIN', 'SUPER_ADMIN'].includes(role))
  const [params] = useSearchParams()
  const prefill = useLocation().state?.decision
  const demandContext = useLocation().state?.demand
  const reserved = useLocation().state?.reservedDecision
  const requested = Object.hasOwn(models,params.get('type')) ? params.get('type') : 'TRANSPORTATION'
  const [advanced, setAdvanced] = useState(false)
  const [scenario, setScenario] = useState(() => ({...emptyScenario(requested),objectiveUnit:'EGP',
    ...(requested==='EOQ'&&prefill?{ annualDemand:String(prefill.annualDemand??''),orderingCost:String(prefill.orderingCost??''),
      annualHoldingCost:String(prefill.holdingCost??''),quantityUnit:prefill.unit||'' }:{ }),
    ...(requested==='TRANSPORTATION'&&reserved?{quantityUnit:reserved.unit,integer:reserved.integer,
      sources:[{name:reserved.source,capacity:String(reserved.quantity)}],
      demands:[{name:'Order requirement',quantity:String(reserved.quantity)}],
      routes:[{name:'Reserved route',source:reserved.source,demand:'Order requirement',unitCost:'',baseline:''}]}:{})}))
  const [snapshot, setSnapshot] = useState(()=>requested==='EOQ'&&prefill?prefill.label:requested==='TRANSPORTATION'&&reserved?reserved.label:'')
  const [stockRevision, setStockRevision] = useState(0)
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const request = useRef(null)
  const output = useRef(null)
  const { type, compare, demo, quantityUnit, objectiveUnit } = scenario
  const payload = useMemo(() => solvePayload(scenario), [scenario])
  const unit = type === 'LINEAR' ? objectiveUnit.trim() : objectiveUnit.trim().toUpperCase()
  const objectiveLabel = type === 'EOQ' ? `${unit} / year` : unit

  useEffect(() => () => request.current?.abort(), [])
  useEffect(() => {
    if (result || error) output.current?.focus()
  }, [result, error])

  function clearSolve() {
    if (request.current) {
      request.current.abort()
      request.current = null
      setBusy(false)
    }
    setResult(null)
    setError('')
  }

  function replace(next, stock = '') {
    clearSolve()
    setScenario(next)
    setSnapshot(stock)
    setStockRevision(revision => revision + 1)
  }

  function change(next) {
    clearSolve()
    setScenario(current => ({ ...current, ...next }))
  }

  async function solve(event) {
    event.preventDefault()
    if (request.current) return
    const controller = new AbortController()
    request.current = controller
    setBusy(true)
    setError('')
    setResult(null)
    try {
      const solved = await apiRequest('/optimization/solve', {
        method: 'POST', body: JSON.stringify(payload), signal: controller.signal,
      })
      if (!controller.signal.aborted) setResult(solved)
    } catch (cause) {
      if (!controller.signal.aborted) setError(cause instanceof TypeError
        ? 'Unable to reach the optimization service. Check the connection and try again.' : cause.message)
    } finally {
      if (request.current === controller) {
        request.current = null
        if (!controller.signal.aborted) setBusy(false)
      }
    }
  }

  if(params.has('risk'))return managesDecisions(roles)?<RiskPlanningPage key={params.toString()}/>:<p role="alert">{bt("Risk planning requires Manager access.")}</p>
  if(params.has('resource'))return managesDecisions(roles)?<ResourcePlanningPage key={params.toString()}/>:<p role="alert">{bt("Resource planning requires Manager access.")}</p>
  if(params.has('procurement'))return managesDecisions(roles)?<AdvancedProcurementPage key={params.toString()}/>:
    <p role="alert">{bt("Advanced procurement scenarios require Manager access.")}</p>
  return <div className="page-enter or-workspace">
    <header className="workspace-heading">
      <div><h1>{bt("Decision Intelligence")}</h1><p>{bt("Compare feasible business decisions using verified optimization models.")}</p></div>
      <div className="or-actions">
        <Link className="secondary-button" to="/decision-center">{bt("Decision & Optimization Center")}</Link>
        {managesDecisions(roles)&&<Link to="/operations-research?procurement=eoq" className="primary-button">{bt("Advanced procurement & inventory")}</Link>}
        {managesDecisions(roles)&&<Link to="/operations-research?resource=capacity" className="secondary-button">{bt("Capacity and resource planning")}</Link>}
        {managesDecisions(roles)&&<Link to="/operations-research?risk=stress" className="secondary-button">{bt("Risk-aware business planning")}</Link>}
        {allowed && <button type="button" className="secondary-button" aria-pressed={advanced}
          onClick={()=>setAdvanced(value=>!value)}>{advanced?bt("Business decision mode"):bt("Advanced Optimization")}</button>}
      </div>
    </header>
    {allowed ? <>
      {!advanced && <nav className="decision-objectives" aria-label={bt("Business objectives")}>
        {Object.entries(objectives).map(([key,label])=><button type="button" key={key} aria-pressed={type===key}
          onClick={()=>replace({...emptyScenario(key),objectiveUnit:'EGP'})}>{bt(label)}</button>)}
      </nav>}
      <form onSubmit={solve}>
        <fieldset className="panel or-form" disabled={busy}>
          <legend className="or-sr-only">{bt("Optimization scenario")}</legend>
          <header className="or-panel-heading">
            <div><h2>{bt("Scenario setup")}</h2><p>{bt(models[type][1])}</p></div>
            <div className="or-actions">
              <button type="button" className="secondary-button" onClick={() => replace(demoScenario(type))}>
                <FlaskConical size={16} aria-hidden="true" />{bt("Load demonstration")+" "}</button>
              <button type="button" className="secondary-button" onClick={() => replace(emptyScenario(type))}>{bt("Reset")}</button>
            </div>
          </header>
          {demo && <p className="or-note" role="status">{bt("Demonstration scenario · synthetic inputs")}</p>}
          {snapshot && <p className="or-note" role="status">{bt("Started from")+" "}{snapshot}{bt(". Values can be edited for planning.")}</p>}
          <div className="or-fields">
            {advanced && <label>{bt("Model")}<select value={type} onChange={event => replace(emptyScenario(event.target.value))}>
              {Object.entries(models).map(([key, [label]]) => <option key={key} value={key}>{bt(label)}</option>)}
            </select></label>}
            <label>{bt("Quantity unit")}<Field label={bt("Quantity unit")} value={quantityUnit} placeholder={bt("e.g. units")}
              onChange={value => change({ quantityUnit: value })} /></label>
            <label>{type === 'LINEAR' ? bt("Objective unit") : bt("Currency code")}
              <Field label={type === 'LINEAR' ? bt("Objective unit") : bt("Currency code")} value={objectiveUnit}
                placeholder={bt("e.g. EGP")} onChange={value => change({ objectiveUnit: value })} />
            </label>
            {type === 'LINEAR' && <label>{bt("Objective direction")}<select value={scenario.goal}
              onChange={event => change({ goal: event.target.value })}>
              <option value="MAXIMIZE">{bt("Maximize")}</option><option value="MINIMIZE">{bt("Minimize")}</option>
            </select></label>}
          </div>
          {['WAREHOUSE','TRANSPORTATION'].includes(type) && !(reserved&&snapshot===reserved.label) && <InventoryImport key={stockRevision} initialProduct={params.get('productId')}
            onImport={(values, label) => {
              const imported={...emptyScenario(type),objectiveUnit:'EGP',...values}
              if(demandContext?.quantity>0) {
                const required=values.integer?Math.ceil(demandContext.quantity):demandContext.quantity
                imported.demands=[{name:'Planning requirement',quantity:String(required)}]
                imported.routes=values.sources.map(source=>({name:source.name,source:source.name,demand:'Planning requirement',unitCost:'',baseline:''}))
              }
              replace(imported,demandContext?.quantity>0?label+' · '+demandContext.label:label)
            }} />}
          {type==='EOQ' && <p className="or-note"><Link to={'/demand-planning?'+new URLSearchParams({
            ...(params.get('productId')?{productId:params.get('productId')}:{}),horizon:'30'})}>{bt("Use Demand Forecasting")}</Link>{" "+bt("to calculate eligible annual demand with ordering and holding assumptions.")}</p>}
          <div className="or-toggles">
            {type !== 'LINEAR' && <label><input type="checkbox"
              checked={type === 'EOQ' ? scenario.wholeUnits : scenario.integer}
              onChange={event => change({ [type === 'EOQ' ? 'wholeUnits' : 'integer']: event.target.checked })} />
              {type === 'EOQ' ? bt("Whole-unit order sizes") : bt("Whole-unit quantities")}</label>}
            <label><input type="checkbox" checked={compare} onChange={event => change({ compare: event.target.checked })} />{" "+bt("Compare with a baseline")}</label>
          </div>
          {type === 'LINEAR' ? <LinearEditor scenario={scenario} change={change} advanced={advanced} />
            : type === 'EOQ' ? <EoqEditor scenario={scenario} change={change} />
              : <AllocationEditor scenario={scenario} change={change} />}
          <div className="or-submit">
            <button type="submit" className="primary-button"><Play size={15} aria-hidden="true" />
              {busy ? bt("Solving…") : bt("Solve scenario")}
            </button>
            <p>{bt("Estimates are for planning. Solving a scenario makes no ERP changes.")}</p>
          </div>
        </fieldset>
      </form>
      <section className="panel or-output" tabIndex={-1} ref={output} aria-labelledby="or-result-heading" aria-busy={busy}>
        <header className="or-panel-heading"><h2 id="or-result-heading">{bt("Optimization results")}</h2>
          {result && statuses[result.status] && <span className={`badge ${statuses[result.status][1]}`}>{bt(statuses[result.status][0])}</span>}
          {error && <span className="badge danger">{bt("Solve failed")}</span>}
        </header>
        {busy ? <p role="status">{bt("Solving and checking the model…")}</p> : error
          ? <p className="module-error" role="alert">{bt(error)}</p> : result
            ? <Results result={result} scenario={scenario} objectiveUnit={objectiveLabel} />
            : <div className="workspace-empty"><Calculator size={24} aria-hidden="true" />
              <strong>{bt("No solution yet")}</strong><span>{bt("Enter your inputs or load a demonstration and solve.")}</span></div>}
      </section>
    </> : <div className="panel workspace-empty" role="status">{bt("This workspace requires Manager, Admin, or Super Admin access.")}</div>}
  </div>
}

function Results({ result, scenario, objectiveUnit }) {
  const {t:bt,number,percent,money}=useI18n('biSuite')
  const format = value => value == null ? '\u2014' : number(value,{maximumFractionDigits:6,...(value!==0&&(Math.abs(value)<0.000001||Math.abs(value)>=1e12)?{notation:'scientific',maximumFractionDigits:4}:{})})
  const formattedObjective = value => objectiveUnit==='EGP' ? money(value) : format(value)+' '+bt(objectiveUnit)
  const { type, quantityUnit } = scenario
  const { objective, comparison, assignments, constraints, assumptions, warnings } = result
  const routes = scenario.routes
  const showContribution = type !== 'EOQ'
  const chart = assignments.filter(row => row.quantity !== 0)
    .sort((first, second) => Math.abs(second.quantity) - Math.abs(first.quantity)).slice(0, 8)
  const comparisonLabel = type === 'LINEAR' && scenario.goal === 'MAXIMIZE' ? 'Objective improvement' : 'Savings'
  return <>
    <p className="or-result-status" role="status">{bt(result.message)}</p>
    {warnings.map(warning => <p className="or-warning" key={warning}>{bt(warning)}</p>)}
    {objective != null && <>
      <StatStrip items={[
        [type === 'EOQ' ? 'Annual relevant cost' : 'Objective value', formattedObjective(objective)],
        ...(comparison ? [
          ['Baseline objective', formattedObjective(comparison.baselineObjective)],
          [comparisonLabel, formattedObjective(comparison.improvement),
            comparison.improvementPercent != null ? percent(comparison.improvementPercent / 100) : bt('Percentage requires a positive baseline')],
        ] : []),
      ]} />
      {['OPTIMAL','FEASIBLE'].includes(result.status)&&assignments.length>0&&<section className="or-recommendation" aria-label={bt('Recommended decision')}>
        <h3>{bt('Recommended decision')}</h3>
        <p>{bt(type==='EOQ'?'Review the suggested order quantity before preparing a purchase.':type==='LINEAR'?'Use the recommended product or resource quantities to review your business plan.':'Review these suggested quantities before planning actual movements.')}</p>
        <ul>{assignments.filter(row=>row.quantity!==0).slice(0,5).map(row=><li key={row.name}><bdi>{type==='EOQ'?bt(row.name):row.name}</bdi> <strong>{format(row.quantity)} {bt(quantityUnit)}</strong></li>)}</ul>
        {scenario.demo?<p>{bt('Demonstration only. Replace the sample inputs with your own planning evidence.')}</p>:<p>{bt('Recommendations are advisory. Confirm quantities, costs and approvals in the relevant ERP workflow.')}</p>}
        <Link className="secondary-button" to="/decision-center">{bt('Review business decisions')}</Link>
      </section>}
      {comparison && comparison.baselineObjective >= 0 && objective >= 0 &&
        <MetricComparison items={[{ name: bt('Objective comparison'), baselineValue: comparison.baselineObjective,
          proposedValue: objective, unit: objectiveUnit }]} />}
      <section className="or-result-section">
        <h3>{type === 'EOQ' ? bt("Recommended order size") : type === 'LINEAR' ? bt("Decision variables") : bt("Recommended allocation")}</h3>
        {chart.length > 1 && <div className="or-bars" role="group" aria-label={bt("Largest quantities by magnitude")}>
          <p>{bt("Largest quantities by magnitude")}</p>
          {chart.map(row => <div key={row.name}>
            <span title={row.name}>{bt(row.name)}</span>
            <progress aria-label={`${row.name}, absolute quantity`} value={Math.abs(row.quantity)} max={Math.abs(chart[0].quantity)} />
            <strong>{format(row.quantity)}</strong>
          </div>)}
        </div>}
        <ResultsTable label={bt("Solution quantities")} headers={[
          type === 'EOQ' ? 'Measure' : routes ? 'Lane' : 'Variable',
          ...(routes ? ['Source', 'Demand'] : []), bt('Quantity ({unit})',{unit:bt(quantityUnit)}),
          ...(showContribution ? [bt('{metric} ({unit})',{metric:bt(type==='LINEAR'?'Objective contribution':'Cost'),unit:objectiveUnit})] : []),
        ]} rows={assignments.map((row, index) => [
          type==='EOQ'?bt(row.name):row.name, ...(routes ? [routes[index].source, routes[index].demand] : []), format(row.quantity),
          ...(showContribution ? [format(row.contribution)] : []),
        ])} />
      </section>
      {!!constraints.length && <section className="or-result-section">
        <h3>{bt("Constraint utilization")}</h3>
        <p className="or-hint">{bt("Slack is the distance to the nearest specified bound.")}</p>
        <ResultsTable label={bt("Constraint utilization")} headers={['Constraint', 'Activity', 'Lower', 'Upper', 'Slack', 'Upper bound used']}
          rows={constraints.map(row => [
            bt(row.name), format(row.activity), format(row.lower), format(row.upper), format(row.slack),
            row.upper > 0 && row.activity >= 0 ? percent(row.activity / row.upper) : '—',
          ])} />
      </section>}
    </>}
    {!!assumptions.length && <section className="or-assumptions">
      <h3>{bt("Model assumptions")}</h3><ul>{assumptions.map(note => <li key={note}>{bt(note)}</li>)}</ul>
    </section>}
  </>
}

function ResultsTable({ label, headers, rows }) {
  const {t:bt}=useI18n('biSuite')
  return <div className="table-scroll" role="region" aria-label={label} tabIndex={0}>
    <table className="data-table">
      <thead><tr>{headers.map(header => <th scope="col" key={header}>{bt(header)}</th>)}</tr></thead>
      <tbody>{rows.map(([name, ...cells]) => <tr key={name}><th scope="row">{name}</th>
        {cells.map((value, index) => <td key={index}>{value}</td>)}</tr>)}</tbody>
    </table>
  </div>
}
