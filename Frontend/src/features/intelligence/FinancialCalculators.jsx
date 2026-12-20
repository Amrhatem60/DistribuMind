import { useI18n } from '../../i18n/LocaleProvider'
import { useState } from 'react'
import { apiRequest } from '../../services/api'
import { Metrics, Panel, Table, today, Trend, useReportFormat } from './reportUi'

const models = {
  PRESENT_VALUE: 'Present value', FUTURE_VALUE: 'Future value', NPV: 'Net present value',
  CONTRIBUTION: 'Discounted economic contribution', REQUIRED_COLLECTION: 'Required future collection'
}
const freshFlow = (id) => ({ id, label: '', amount: '', years: '', date: '' })
const initialValue = () => ({ mode: 'PRESENT_VALUE', timing: 'DATED', basis: 'NOMINAL', ratePercent: '', baseDate: today(), flows: [freshFlow(0)] })
const initialEarly = () => ({ basis: 'NOMINAL', amount: '', discountPercent: '', ratePercent: '', asOf: today(), early: '', normal: '' })
const demoValue = t => ({ ...initialValue(), mode: 'CONTRIBUTION', timing: 'FRACTIONAL', ratePercent: '25', flows: [
  { ...freshFlow(0), label: t('Collection'), amount: '100000', years: '0.5' },
  { ...freshFlow(1), label: t('Product cost'), amount: '-90000', years: '0' }
] })
function demoEarly() {
  const asOf = today()
  const normal = new Date(`${asOf}T12:00:00Z`)
  normal.setUTCDate(normal.getUTCDate() + 60)
  return { ...initialEarly(), amount: '100000', discountPercent: '2', ratePercent: '25', early: asOf, normal: normal.toISOString().slice(0, 10) }
}

export function FinancialCalculators({ endpoint, early = false }) {
  const {t:bt}=useI18n('biSuite')
  const [form, setForm] = useState(early ? initialEarly : initialValue)
  const [scenario, setScenario] = useState(false)
  const [response, setResponse] = useState({})
  const [running, setRunning] = useState(false)
  const update = (event) => {
    const { name, value } = event.target
    setScenario(false)
    setForm((state) => ({ ...state, [name]: value,
      ...(name === 'mode' && value !== 'NPV' && value !== 'CONTRIBUTION' ? { flows: state.flows.slice(0, 1) } : {}) }))
  }
  const changeFlow = (id, key, value) => {
    setScenario(false)
    setForm((state) => ({ ...state, flows: state.flows.map((flow) => flow.id === id ? { ...flow, [key]: value } : flow) }))
  }
  async function run(event) {
    event.preventDefault()
    setRunning(true)
    setResponse({})
    const body = early ? form : {
      mode: form.mode, timing: form.timing, basis: form.basis, ratePercent: form.ratePercent,
      ...(form.timing === 'DATED' ? { baseDate: form.baseDate } : {}),
      entries: form.flows.map(({ label, amount, date, years }) => form.timing === 'DATED' ? { label, amount, date } : { label, amount, years })
    }
    try {
      const result = await apiRequest(`${endpoint}/${early ? 'early-payment' : 'value'}`, { method: 'POST', body: JSON.stringify(body) })
      setResponse({ result, form })
    } catch (error) { setResponse({ error: error.message, form }) }
    finally { setRunning(false) }
  }

  const visible = response.form === form ? response : {}
  const many = form.mode === 'NPV' || form.mode === 'CONTRIBUTION'
  const fractional = form.timing === 'FRACTIONAL'
  return <Panel title={early ? bt("Early payment comparison") : bt("Time value of money")}
    detail={early ? bt("Compare full and discounted collections at the same valuation date using ACT/365F.")
      : bt("Discount or compound scenario cash flows using annual effective rates. Dated calculations use actual calendar days divided by 365.")}>
    <button className="bi-secondary" onClick={() => { setForm(early ? demoEarly() : demoValue(bt)); setScenario(true) }}>
      {early ? bt("Load illustrative offer") : bt("Load illustrative sale")}
    </button>
    {scenario && <p className="bi-notice">{early ? bt("Illustrative offer · 2% discount to collect 60 days earlier.")
      : bt("Illustrative sale · EGP 100,000 in exactly 0.5 years, EGP 90,000 paid today and a 25% annual rate.")}</p>}
    <form onSubmit={run} className="bi-model" aria-busy={running}>
      <fieldset disabled={running}>
        <div className="bi-fields">
          {!early && <>
            <label>{bt("Calculation")}<select name="mode" value={form.mode} onChange={update}>{Object.entries(models).map(([key, label]) => <option key={key} value={key}>{bt(label)}</option>)}</select></label>
            <label>{bt("Timing")}<select name="timing" value={form.timing} onChange={update}><option value="DATED">{bt("Calendar dates")}</option><option value="FRACTIONAL">{bt("Explicit years")}</option></select></label>
          </>}
          <label>{bt("Amount and rate basis")}<select name="basis" value={form.basis} onChange={update}><option value="NOMINAL">{bt("Nominal EGP and nominal rate")}</option><option value="REAL">{bt("Constant purchasing power and real rate")}</option></select></label>
          <label>{bt("Annual effective rate (%)")}<input name="ratePercent" type="number" required min="-99" max="500" step="any" value={form.ratePercent} onChange={update} /></label>
          {early ? <>
            <label>{bt("Invoice amount (EGP)")}<input type="number" required min="0.01" max="1000000000" step="0.01" name="amount" value={form.amount} onChange={update} /></label>
            <label>{bt("Proposed discount (%)")}<input type="number" required min="0" max="99.99" step="any" name="discountPercent" value={form.discountPercent} onChange={update} /></label>
            <label>{bt("Valuation date")}<input type="date" required name="asOf" value={form.asOf} onChange={update} /></label>
            <label>{bt("Early collection date")}<input type="date" required name="early" min={form.asOf} value={form.early} onChange={update} /></label>
            <label>{bt("Normal due date")}<input type="date" required name="normal" min={form.early || form.asOf} value={form.normal} onChange={update} /></label>
          </> : !fractional && <label>{bt("Valuation date")}<input type="date" required name="baseDate" value={form.baseDate} onChange={update} /></label>}
        </div>
        {!early && <div className="bi-flows">
          {form.flows.map((flow, index) => <div className="bi-flow" key={flow.id}>
            <label>{bt("Flow label")}<input required maxLength={80} value={flow.label} onChange={(e) => changeFlow(flow.id, 'label', e.target.value)} /></label>
            <label>{bt("Amount (EGP)")}<input type="number" required min={many ? '-1000000000' : '0'} max="1000000000" step="0.01" value={flow.amount} onChange={(e) => changeFlow(flow.id, 'amount', e.target.value)} /></label>
            {fractional ? <label>{bt("Years")}<input type="number" required min="0" max="50" step="any" value={flow.years} onChange={(e) => changeFlow(flow.id, 'years', e.target.value)} /></label>
              : <label>{bt("Cash flow date")}<input type="date" required min={form.baseDate} value={flow.date} onChange={(e) => changeFlow(flow.id, 'date', e.target.value)} /></label>}
            {form.flows.length > 1 && <button type="button" className="bi-secondary" aria-label={`Remove flow ${index + 1}`}
              onClick={() => { setScenario(false); setForm({ ...form, flows: form.flows.filter(({ id }) => id !== flow.id) }) }}>{bt("Remove")}</button>}
          </div>)}
          {many && form.flows.length < 100 && <button type="button" className="bi-secondary" onClick={() => {
            setScenario(false)
            setForm({ ...form, flows: [...form.flows, freshFlow(Math.max(...form.flows.map((flow) => flow.id)) + 1)] })
          }}>{bt("Add cash flow")}</button>}
        </div>}
        <button className="bi-primary">{running ? bt("Calculating…") : early ? bt("Compare collections") : bt("Calculate")}</button>
      </fieldset>
    </form>
    <p className="bi-period">{bt("Enter amounts and rates on the same basis. Use a negative amount for a modeled outflow in a multi-flow scenario. Scenarios are advisory.")}</p>
    {visible.error && <p role="alert" className="bi-error">{bt(visible.error)}</p>}
    {visible.result && (early ? <EarlyResult result={visible.result} /> : <ValueResult result={visible.result} scenario={scenario} />)}
  </Panel>
}

function ValueResult({ result, scenario }) {
  const {t:localizeUi}=useI18n('biSuite')
  const { money, qty } = useReportFormat()
  const forward = result.mode === 'FUTURE_VALUE' || result.mode === 'REQUIRED_COLLECTION'
  return <div className="bi-result" role="status">
    <Metrics items={[[result.mode === 'CONTRIBUTION' ? 'Undiscounted contribution' : 'Undiscounted amount', money(result.nominalTotal)],
      [models[result.mode], money(result.equivalentTotal)]]} />
    <Table columns={['Cash flow', 'Years', 'Entered amount', 'Factor', forward ? 'Future equivalent' : 'Present equivalent']}
      rows={result.values.map((r, i) => [i, r.label, qty(r.years), money(r.amount), r.factor.toLocaleString('en-EG', { maximumFractionDigits: 10 }), money(r.equivalent)])} />
    <Trend rows={result.values} dateKey="label" series={[['amount', 'Entered amount'], ['equivalent', forward ? 'Future equivalent' : 'Present equivalent']]} />
    {scenario && <p className="bi-notice">{localizeUi("The delayed collection reduces the economic value of the sale. The negative discounted contribution measures time-adjusted value, while the undiscounted contribution is EGP 10,000.")}</p>}
  </div>
}

function EarlyResult({ result }) {
  const {t:localizeUi}=useI18n('biSuite')
  const { money, pct } = useReportFormat()
  const comparison = result.benefit > 0 ? 'The early offer has the higher present value.' :
    result.benefit < 0 ? 'The full normal-date collection has the higher present value.' : 'The options have equal present value at the stated precision.'
  return <div className="bi-result" role="status">
    <Metrics items={[[ 'Early collection PV', money(result.earlyPresentValue)], ['Normal collection PV', money(result.normalPresentValue)],
      ['Early collection benefit', money(result.benefit)], ['Break-even discount', pct(result.breakEvenDiscountPercent)],
      ['Implied annual financing cost', pct(result.impliedAnnualPercent)]]} />
    <Trend dateKey="label" rows={[{ label: localizeUi('Early'), collection: result.earlyCollection, pv: result.earlyPresentValue },
      { label: localizeUi('Normal'), collection: result.normalCollection, pv: result.normalPresentValue }]} series={[[ 'collection', 'Collection' ], ['pv', 'Present value']]} />
    <p className="bi-notice">{localizeUi(comparison)}{" "+localizeUi("The comparison assumes collection on the entered dates and excludes additional costs or default risk.")}</p>
  </div>
}
