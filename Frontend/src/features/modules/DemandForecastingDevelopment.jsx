import { managesDecisions, mayForecast } from '../../services/capabilities'
import { useI18n } from '../../i18n/LocaleProvider'
import { useEffect, useRef, useState } from 'react'
import { Link, useOutletContext, useSearchParams } from 'react-router-dom'
import { ChartNoAxesCombined } from 'lucide-react'
import { apiRequest } from '../../services/api'
import { Metrics, Panel, Table, useReportFormat } from '../intelligence/reportUi'
import { Bar, BarChart, CartesianGrid, Legend, Line, LineChart, ReferenceLine, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { coverageMonths, forecastChart, forecastInput, ForecastEndpoint, previousDays } from './forecastPresentation'
import '../intelligence/intelligence.css'
import './demandForecasting.css'

const methods = [
  ['Naive', 'Every future period equals the latest observed period. This is the reference model.'],
  ['Moving average', 'Every future period equals the mean of the last seven observations or all available periods when fewer than seven exist.'],
  ['Exponential smoothing', 'Start the level at the first observation. Each update is 0.35 × observation + 0.65 × previous level. Forecast the final level.'],
  ['Ridge trend', 'Regress up to 56 recent training observations on centered, scaled time. Ridge shrinks the slope with a fixed penalty of 0.002 per point. Negative predictions are clipped to zero.'],
  ['Croston SBA', 'Smooth positive issue sizes and inter-arrival gaps with α = 0.15. Forecast (1 − α/2) × size / gap.'],
  ['Seasonal naive', 'Repeat the most recent seven-day cycle after at least two cycles appear in every daily training fold. A yearly season for weekly data needs more history.'],
]

const inputTemplate = {
  productId: '', warehouseId: '', from: '', to: '', horizon: '7', frequency: 'DAILY',
  leadTimeDays: '', serviceLevel: '', orderingCost: '', holdingCost: '',
}

function ForecastConfiguration({ form, options, update, submit, busy }) {
  const {t:bt}=useI18n('biSuite')
  const [productSearch,setProductSearch]=useState('')
  const [warehouseSearch,setWarehouseSearch]=useState('')
  const matches=(text,value)=>text.toLowerCase().includes(value.toLowerCase().trim())
  return <form className="forecast-config" onSubmit={submit} aria-label={bt("Forecast configuration")}>
    <div className="forecast-controls">
      <label>{bt("Product")}<input aria-label={bt("Search products")} placeholder={bt("Search by SKU or name")} value={productSearch} onChange={event=>setProductSearch(event.target.value)}/>
        <select name="productId" value={form.productId} onChange={update} required>
        <option value="">{bt("Choose a product")}</option>
        {options.products.filter(p=>p.id===form.productId||matches(p.sku+' '+p.name,productSearch)).map(p => <option key={p.id} value={p.id}>{p.sku} · {p.name}</option>)}
      </select></label>
      <label>{bt("Warehouse")}<input aria-label={bt("Search warehouses")} placeholder={bt("Search warehouses")} value={warehouseSearch} onChange={event=>setWarehouseSearch(event.target.value)}/>
        <select name="warehouseId" value={form.warehouseId} onChange={update}>
        <option value="">{bt("All authorized stocking warehouses")}</option>
        {options.warehouses.filter(w=>w.id===form.warehouseId||matches(w.name,warehouseSearch)).map(w => <option key={w.id} value={w.id}>{w.name}</option>)}
      </select></label>
      <label>{bt("History from")}<input type="date" name="from" required max={form.to} value={form.from} onChange={update} /></label>
      <label>{bt("History through")}<input type="date" name="to" required min={form.from} max={options.latestHistoryDate}
        value={form.to} onChange={update} /></label>
      <label>{bt("Horizon")}<select name="horizon" value={form.horizon} onChange={update}>
        {[7, 30, 90].map(days => <option key={days} value={days}>{bt("Next")+" "}{days}{" "+bt("days")}</option>)}
      </select></label>
      <label>{bt("Aggregation")}<select name="frequency" value={form.frequency} onChange={update}>
        <option value="DAILY">{bt("Daily")}</option><option value="WEEKLY">{bt("Weekly (7-day blocks)")}</option>
      </select></label>
    </div>
    <details className="forecast-assumptions"><summary>{bt("Inventory planning assumptions")}</summary>
      <div className="forecast-controls">
        <label>{bt("Lead time (days)")}<input name="leadTimeDays" type="number" min="1" max="90" value={form.leadTimeDays} onChange={update} /></label>
        <label>{bt("Service level (%)")}<input name="serviceLevel" type="number" min="50" max="99" step="any" value={form.serviceLevel} onChange={update} /></label>
        <label>{bt("Ordering cost (EGP/order)")}<input name="orderingCost" type="number" min="0.000001" max="1000000000" step="any" value={form.orderingCost} onChange={update} /></label>
        <label>{bt("Holding cost (EGP/unit/year)")}<input name="holdingCost" type="number" min="0.000001" max="1000000000" step="any" value={form.holdingCost} onChange={update} /></label>
      </div>
    </details>
    <div className="forecast-actions">
      <button type="submit" className="bi-primary" disabled={busy}><ChartNoAxesCombined size={16} />
        {busy ? bt("Generating forecast…") : bt("Generate forecast")}</button>
      
    </div>
  </form>
}

const tabs = ['Forecast Overview', 'Model Analysis', 'Inventory Planning', 'Data Quality']

function ForecastTrend({ rows, boundary, historical = 'Recorded issues', projected = 'Forecast' }) {
  const { t, qty, formatDate } = useReportFormat()
  if (!rows.some(row => row.actual != null || row.predicted != null)) {
    return <p className="bi-empty">{t('No observed quantities in this selection.')}</p>
  }
  return <div className="forecast-chart" role="group" aria-label={`${t(historical)} · ${t(projected)}`}>
    <ResponsiveContainer width="100%" height="100%" minWidth={0}>
      <LineChart data={rows} margin={{ top: 16, right: 20, bottom: 5, left: 0 }}>
        <CartesianGrid vertical={false} stroke="#e2e8f0" />
        <XAxis dataKey="date" minTickGap={28} tick={{ fontSize: 11 }} tickFormatter={formatDate}/>
        <YAxis width={42} tickFormatter={qty} tick={{ fontSize: 11 }} />
        <Tooltip formatter={qty} labelFormatter={formatDate}/>
        <Legend />
        {boundary && <ReferenceLine x={boundary} stroke="#8496aa" strokeDasharray="3 4" label={{value:t('Forecast begins'),position:'insideTopRight',fontSize:11}} />}
        <Line dataKey="actual" name={t(historical)} stroke="var(--navy)" strokeWidth={2.3}
          dot={rows.length < 9} connectNulls={false} isAnimationActive={false} />
        <Line dataKey="predicted" name={t(projected)} stroke="var(--steel)" strokeWidth={2.5} strokeDasharray="7 4"
          dot={rows.length < 9} connectNulls={false} isAnimationActive={false} />
      </LineChart>
    </ResponsiveContainer>
  </div>
}

function ConfidenceNotice({ result }) {
  const {t:bt}=useI18n('biSuite')
  if (result.confidence !== 'LIMITED') return null
  return <aside className="forecast-notice" role="note">
    <strong>{result.status === 'LIMITED_BASELINE' ? bt("Limited-confidence baseline") : bt("Limited confidence")}</strong>
    <span>{result.confidenceReasons.map(reason=>bt(reason)).join(' ')}</span>
  </aside>
}

function Overview({ product, result, target, warehouses, inventory }) {
  const { amount,t } = useReportFormat()
  const plan=result.inventoryPlan
  const firstFuture = result.forecast[0]?.date
  const status = result.status === 'INSUFFICIENT_DATA' ? 'Insufficient data'
    : result.confidence === 'LIMITED' ? 'Limited confidence' : 'Evaluated forecast'
  return <Panel title={t("Demand history and forecast")}
    detail={`${product.sku} · ${product.name} · ${warehouses.map(w => w.name).join(', ') || 'No stocking sites with records'}`}>
    <Metrics items={[
      ['Available inventory', amount(inventory?.available,product.unit)],
      ['Expected issues', amount(result.total, product.unit)],
      ['Projected shortage', amount(plan?.shortage,product.unit)],
      ['Projected remaining inventory', amount(plan?.remainingAfterHorizon,product.unit)],
      ['Replenishment estimate', amount(plan?.replenishment,product.unit)],
      ['Selected model', t(result.selectedModel || 'Unavailable')],
      ['Forecast confidence', t(status)],
    ]} />
    {plan?.shortage>0&&<p className="forecast-notice" role="status">{t('Review replenishment using the current stock, confirmed commitments and authorized incoming quantities in Inventory Planning.')}</p>}
    <ConfidenceNotice result={result} />
    {result.status === 'INSUFFICIENT_DATA' && <p role="status" className="forecast-notice">{t(result.reason)}</p>}
    <div className="forecast-period">
      <span><strong>{t("History")}</strong> {result.history[0]?.date}{" "+t("to")+" "}{result.history.at(-1)?.through}</span>
      {firstFuture && <span><strong>{t("Forecast")}</strong> {firstFuture}{" "+t("to")+" "}{result.forecast.at(-1).through}</span>}
    </div>
    <ForecastTrend rows={forecastChart(result.history, result.forecast)} boundary={firstFuture} />
    {result.inventoryPlan && <p className="forecast-summary">{" "+t("At current available stock, this scenario projects a shortage of")+" "}{amount(result.inventoryPlan.shortage, product.unit)}
      {' '}{t("and")+" "}{amount(result.inventoryPlan.remainingAfterHorizon, product.unit)}{" "+t("remaining at the horizon.")+" "}</p>}
    <p className="forecast-summary">{t(target)}{" "+t("in")+" "}{product.unit}. {t(result.intervals)}</p>
    {!!result.forecast.length && <details><summary>{t("Forecast quantities by date")}</summary>
      <Table columns={['From', 'Through', 'Expected quantity']} rows={result.forecast.map(point =>
        [point.date, point.date, point.through, amount(point.quantity, product.unit)])} />
    </details>}
  </Panel>
}

function InventoryPlan({ inventory, stockAsOf, result, eoq, product, commitments, assumptions }) {
  const {t:bt}=useI18n('biSuite')
  const { money, qty, amount } = useReportFormat()
  const manager=managesDecisions(useOutletContext()?.roles || [])
  const unit = product.unit
  const plan = result.inventoryPlan
  const coverage = plan?.stockCoverageDays == null
    ? plan?.coverageAtLeastDays == null ? 'Unavailable' : `At least ${plan.coverageAtLeastDays} days`
    : `${qty(plan.stockCoverageDays)} days`
  return <div className="forecast-tab-grid">
    <Panel title={bt("Stock outlook")} detail={`Sellable inventory as of ${stockAsOf} (Cairo).`}>
      <ConfidenceNotice result={result} />
      <Metrics items={[
        ['Available inventory', amount(inventory.available, unit)],
        ['Expected issues', amount(result.total, unit)],
        ['Estimated coverage', coverage],
        ['Projected shortage', amount(plan?.shortage, unit)],
        ['Replenishment estimate', amount(plan?.replenishment, unit)],
        ['Projected remaining inventory', amount(plan?.remainingAfterHorizon, unit), 'Before receipts'],
      ]} />
      <ComparisonBars items={[['Available inventory',inventory.available],['Expected issues',result.total],
        ['Projected remaining',plan?.remainingAfterHorizon],['Shortage',plan?.shortage]]} unit={unit}/>
      <p className="forecast-summary">{bt("On hand")+" "}{amount(inventory.onHand, unit)}{" "+bt("· Reserved")+" "}{amount(inventory.reserved, unit)}{bt(". Available = on hand − reserved. Shortage = max(0, expected issues − available). Projected remaining = max(0, available − expected issues). Held and in-transit units are outside available stock.")}</p>
    </Panel>
    <Panel title={bt("Confirmed demand and authorized supply")} detail={bt("Current commitments shown alongside the forecast.")}>
      <Metrics items={[
        ['Outstanding confirmed demand', amount(commitments?.openDemand, unit)],
        ['Reserved toward open demand', amount(commitments?.reservedForOpenDemand, unit)],
        ['Unreserved outstanding demand', amount(commitments?.unreservedDemand, unit)],
        ['Authorized incoming quantity', amount(commitments?.authorizedIncoming, unit)],
        ['Dated in the current horizon', amount(commitments?.datedThroughHorizon, unit)],
      ]} />
      <p>{bt("Outstanding = ordered less fulfilled for confirmed and partially fulfilled orders. Incoming counts remaining approved receiving authority. Proposed purchase orders are excluded. Review commitments and arrival dates before placing an order.")}</p>
    </Panel>
    <Panel title={bt("Reorder point and EOQ")}
      detail={`Assumptions · Lead time ${assumptions.leadTimeDays ? assumptions.leadTimeDays + ' days' : 'unavailable'} · Service level ${assumptions.serviceLevel ? assumptions.serviceLevel + '%' : 'unavailable'}.`}>
      <Metrics items={[
        ['Lead-time demand', amount(plan?.leadTimeDemand, unit)],
        ['Safety stock', amount(plan?.safetyStock, unit)],
        ['Reorder point', amount(plan?.reorderPoint, unit), plan?.reorderBasis === 'LEAD_TIME_ONLY' ? 'Lead-time demand only' : null],
        ['Reorder signal', plan?.reorderNow == null ? 'Unavailable' : plan.reorderNow ? 'Review reorder' : 'Above reorder point'],
        ['Economic order quantity', amount(eoq?.orderQuantity, unit)],
      ]} />
      <p>{plan?.safetyStockMethod || bt("Safety stock requires stable, fully observed daily demand, depletion evidence and a service-level assumption.")}
        {' '}{bt("Reorder point = lead-time demand + safety stock when the buffer is available.")}</p>
      <p>{eoq ? `Existing EOQ solver · ${amount(eoq.annualizedDemand, unit)} annualized · ${money(eoq.annualCost)} annual ordering and holding cost.`
        : bt("EOQ uses the shared solver with annualized expected issues and entered ordering and holding costs when the forecast qualifies.")}</p>
      {manager&&<div className="forecast-decision-links">
        {assumptions.warehouseId&&<Link className="secondary-button" to={'/operations-research?'+new URLSearchParams({resource:'capacity',productId:product.id,warehouseId:assumptions.warehouseId,forecast:'true'})}>{bt("Forecast-informed product mix")}</Link>}
        {assumptions.warehouseId&&<Link className="secondary-button" to={'/operations-research?'+new URLSearchParams({risk:'stress',productId:product.id,warehouseId:assumptions.warehouseId,forecast:'true'})}>{bt("Forecast demand stress assessment")}</Link>}
        {assumptions.warehouseId&&<Link className="secondary-button" to={'/operations-research?'+new URLSearchParams({
          procurement:'eoq',productId:product.id,warehouseId:assumptions.warehouseId,forecast:'true'})}>{bt("Advanced replenishment planning")}</Link>}
        {eoq&&<Link className="secondary-button" to="/operations-research?type=EOQ" state={{decision:{
          annualDemand:eoq.annualizedDemand,orderingCost:assumptions.orderingCost,holdingCost:assumptions.holdingCost,
          unit,label:'Eligible forecast · '+product.name}}}>{bt("Review EOQ in Decision Intelligence")}</Link>}
        <Link className="secondary-button" to={'/operations-research?type=WAREHOUSE&productId='+encodeURIComponent(product.id)}
          state={result.status==='FORECAST'&&result.confidence!=='LIMITED'&&result.total>0?{demand:{
            quantity:result.total,label:'Evaluated forecast demand · whole units rounded up where required'}}:undefined}>{bt("Plan warehouse allocation")}</Link>
      </div>}
    </Panel>
  </div>
}

function ComparisonBars({items,unit}) {
  const {t:bt}=useI18n('biSuite')
  const { amount } = useReportFormat()
  const max=Math.max(1,...items.map(([,n])=>n??0))
  return <div className="forecast-comparison-bars">{items.map(([label,n])=><div key={label}>
    <span>{bt(label)}</span>{n==null?<small>{bt("Unavailable")}</small>:<><div className="forecast-bar-track"><i style={{width:(100*n/max)+'%'}}/></div><b>{amount(n,unit)}</b></>}
  </div>)}</div>
}

function Evaluation({ result }) {
  const {t:bt}=useI18n('biSuite')
  const { qty, pct } = useReportFormat()
  const selected = result.models.find(model => model.name === result.selectedModel)
  const comparison = selected || result.models[0]
  return <div className="forecast-tab-grid">
    <Panel title={bt("Model comparison")} detail={result.reason}>
      <ConfidenceNotice result={result} />
      {comparison && <p>{comparison.folds}{" "+bt("rolling origins ·")+" "}{result.evaluationStepDays}{bt("-day evaluation per origin ·")+" "}{' '}{bt("First train")+" "}{comparison.trainFrom}{" "+bt("to")+" "}{comparison.firstTrainThrough}{" "+bt("· Evaluate")+" "}{comparison.testFrom}{" "+bt("to")+" "}{comparison.testThrough}.</p>}
      <Table columns={['Model', 'MAE', 'RMSE', 'WAPE', 'MAPE', 'Horizon MAE']} empty="No comparable held-out results for this history."
        rows={result.models.map(model => [model.name,
          model.name === result.selectedModel ? <strong>{bt(model.name)}{" "+bt("· Selected")}</strong> : bt(model.name),
          qty(model.mae), qty(model.rmse), pct(model.wape), pct(model.mape), qty(model.horizonMae)])} />
      {!!result.models.some(model=>model.mae!=null)&&<div className="forecast-model-chart" role="img" aria-label={bt("Rolling-origin mean absolute error by model")}>
        <ResponsiveContainer width="100%" height="100%">
          <BarChart data={result.models.filter(model=>model.mae!=null)} layout="vertical" margin={{left:12,right:12}}>
            <CartesianGrid horizontal={false} stroke="#e2e8f0"/><XAxis type="number" tickFormatter={qty}/><YAxis type="category" dataKey="name" tickFormatter={bt} width={112} tick={{fontSize:11}}/>
            <Tooltip formatter={qty}/><Bar dataKey="mae" name="MAE" fill="#315d87" isAnimationActive={false}/>
          </BarChart>
        </ResponsiveContainer>
      </div>}
      {!!result.modelEligibility?.some(model => model.reason) && <details open><summary>{bt("Ineligible models")}</summary>
        <ul className="forecast-limitations">{result.modelEligibility.filter(model => model.reason).map(model =>
          <li key={model.name}><strong>{bt(model.name)}</strong> · {bt(model.reason)}</li>)}</ul>
      </details>}
    </Panel>
    <Panel title={bt("Backtest predictions")} detail={comparison ? `${bt(comparison.name)} · ${bt(selected ? 'Selected model' : 'Naive reference')}` : null}>
      <ForecastTrend rows={comparison?.backtest || []} historical="Actual issues" projected="Held-out prediction" />
      {result.holdout && <p className="forecast-audit">{bt("Separate final holdout")+" "}{result.holdout.testFrom}{" "+bt("to")+" "}{result.holdout.testThrough}
        {' '}{bt("· MAE")+" "}{qty(result.holdout.mae)}{" "+bt("· Horizon WAPE")+" "}{pct(result.holdout.horizonWape)}.</p>}
      {comparison && !result.holdout && <p className="forecast-summary">{bt("History supports rolling evaluation only. There is no separate final audit block.")}</p>}
      <details><summary>{bt("Mathematical methods and metric definitions")}</summary>
        <dl className="forecast-methods">{methods.map(([name, explanation]) => <div key={name}><dt>{bt(name)}</dt><dd>{bt(explanation)}</dd></div>)}</dl>
        <p>{bt("MAE averages absolute errors. RMSE takes the square root of mean squared error. WAPE divides absolute error by total observed units. MAPE averages per-period percentage errors; any zero actual makes MAPE unavailable. Horizon MAE compares demand totals per test window.")}</p>
      </details>
    </Panel>
  </div>
}

function Quality({ result, quality, coverage, limitations, product }) {
  const {t:bt}=useI18n('biSuite')
  const { qty, pct, amount } = useReportFormat()
  const months = coverageMonths(coverage ?? [])
  const zeros = months.reduce((sum, month) => sum + month.zero, 0)
  return <Panel title={bt("Historical coverage")} detail={bt("Daily evidence grouped by calendar month.")}>
    <Metrics items={[
      ['Observed coverage',quality.observedDays+quality.missingDays>0?pct(100*quality.observedDays/(quality.observedDays+quality.missingDays)):'Unavailable'],
      ['Observed days', qty(quality.observedDays)],
      ['Zero-issue days', qty(zeros)],
      ['Missing days', qty(quality.missingDays)],
      ['Known depletion', qty(quality.depletionDays)],
      ['Unverified depletion', qty(quality.depletionUnknownDays)],
    ]} />
    <div className="forecast-coverage-key"><span className="coverage-issue">{bt("Issues recorded")}</span>
      <span className="coverage-zero">{bt("Observed zero")}</span><span className="coverage-missing">{bt("Missing")}</span></div>
    <div className="forecast-coverage" aria-label={bt("Daily coverage grouped by month")}>
      {months.map(month => <div key={month.date}>
        <span>{month.date}</span><div className="forecast-coverage-bar"
          aria-label={`${month.date}: ${month.issues} days with issues, ${month.zero} zero, ${month.missing} missing`}>
          {['issues', 'zero', 'missing'].map((key, index) => month[key] > 0 &&
            <i key={key} className={['coverage-issue', 'coverage-zero', 'coverage-missing'][index]}
              style={{ flexGrow: month[key] }} title={`${month[key]} ${key} days`} />)}
        </div><small>{month.depleted}{" "+bt("depleted ·")+" "}{month.unverified}{" "+bt("unverified")}</small>
      </div>)}
    </div>
    <details><summary>{bt("Historical observations by date")}</summary>
      <Table columns={['From', 'Through', 'Recorded quantity']} rows={result.history.map(point =>
        [point.date, point.date, point.through, point.quantity == null ? 'Unobserved' : amount(point.quantity, product.unit)])} />
    </details>
    <h3>{bt("How to improve the next forecast")}</h3>
    <p>{bt("Use a longer continuous history from an authorized warehouse. Reconcile the opening balance and movement ledger to improve depletion evidence.")}</p>
    <ul className="forecast-limitations">{limitations.map(note => <li key={note}>{bt(note)}</li>)}</ul>
  </Panel>
}

function ForecastResult({ data, assumptions }) {
  const {t:bt}=useI18n('biSuite')
  const [active, setActive] = useState(0)
  const views = [Overview, Evaluation, InventoryPlan, Quality]
  const View = views[active]
  function navigate(event, index) {
    const next = { ArrowRight: (index + 1) % tabs.length, ArrowLeft: (index + tabs.length - 1) % tabs.length,
      Home: 0, End: tabs.length - 1 }[event.key]
    if (next == null) return
    event.preventDefault()
    setActive(next)
    document.getElementById(`forecast-tab-${next}`)?.focus()
  }
  return <div className="forecast-results" aria-label={bt("Forecast results")}>
    <nav role="tablist" aria-label={bt("Forecast views")} className="forecast-tabs">
      {tabs.map((label, index) => <button key={label} type="button" id={`forecast-tab-${index}`} role="tab"
        aria-selected={active === index} aria-controls={`forecast-panel-${index}`} tabIndex={active === index ? 0 : -1}
        onKeyDown={event => navigate(event, index)} onClick={() => setActive(index)}>{bt(label)}</button>)}
    </nav>
    <section role="tabpanel" id={`forecast-panel-${active}`} aria-labelledby={`forecast-tab-${active}`} tabIndex={0}>
      <View {...data} assumptions={assumptions} />
    </section>
  </div>
}

export default function DemandForecasting() {
  const {t}=useReportFormat()
  const user = useOutletContext()
  const [params] = useSearchParams()
  const allowed = mayForecast(user?.roles || [])
  const [options, setOptions] = useState(null)
  const [form, setForm] = useState(inputTemplate)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [data, setData] = useState(null)
  const request = useRef(null)

  useEffect(() => {
    if (!allowed) return
    const controller = new AbortController()
    apiRequest(`${ForecastEndpoint}/options`, { signal: controller.signal }).then(choices => {
      if (controller.signal.aborted) return
      setOptions(choices)
      const productId = params.get('productId')
      const warehouseId = params.get('warehouseId')
      const horizon = params.get('horizon')
      setForm({ ...inputTemplate, from: previousDays(choices.latestHistoryDate, 89), to: choices.latestHistoryDate,
        productId: choices.products.some(row => row.id === productId) ? productId : '',
        warehouseId: choices.warehouses.some(row => row.id === warehouseId) ? warehouseId : '',
        horizon: ['7','30','90'].includes(horizon) ? horizon : inputTemplate.horizon })
    }).catch(error => { if (!controller.signal.aborted) setError(error.message) })
    return () => {
      controller.abort()
      request.current?.abort()
    }
  }, [allowed,params])

  function update(event) {
    request.current?.abort()
    setBusy(false)
    setData(null)
    setError('')
    setForm({ ...form, [event.target.name]: event.target.value })
  }

  async function submit(event) {
    event.preventDefault()
    setError('')
    setData(null)
    const controller = new AbortController()
    request.current?.abort()
    request.current = controller
    try {
      const payload = forecastInput(form)
      setBusy(true)
      const next = await apiRequest(ForecastEndpoint, { method: 'POST', body: JSON.stringify(payload), signal: controller.signal })
      if (!controller.signal.aborted) setData(next)
    } catch (error) {
      if (!controller.signal.aborted) setError(error.message)
    } finally {
      if (!controller.signal.aborted) setBusy(false)
    }
  }

  if (!allowed) return <p role="alert">{t("Demand forecasting requires Manager or Purchasing access.")}</p>
  return <main className="bi forecast-workspace" aria-labelledby="forecast-title">
    <header className="bi-header"><h1 id="forecast-title">{t('Demand Forecasting')}</h1>
      <p>{t("Forecast recorded issues and compare inventory exposure.")}</p></header>
    {error && <p role="alert" className="bi-error">{t(error)}</p>}
    {!options && !error && <p role="status" className="bi-state">{t("Loading authorized products and warehouses…")}</p>}
    {options && (!options.products.length || !options.warehouses.length ? <p className="bi-empty">{" "+t("No active products or authorized warehouses are available.")}</p> :
      <ForecastConfiguration {...{ form, options, update, submit, busy }} />)}
    {busy && <p role="status" className="bi-state">{t("Evaluating the authorized demand history…")}</p>}
    {data && <ForecastResult key={`${data.product.id}-${form.from}-${form.to}-${form.horizon}`} data={data} assumptions={form} />}
  </main>
}

