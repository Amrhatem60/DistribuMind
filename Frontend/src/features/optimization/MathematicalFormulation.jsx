import { solvedEvaluation } from './formulation'

const displayNumber = new Intl.NumberFormat('en', { maximumSignificantDigits: 17 })
const mathNumber = value => Number.isFinite(value) ? String(value).replace('-', '−') : '?'
const resultNumber = value => displayNumber.format(value)

function Var({ index }) { return <><i>x</i><sub>{index + 1}</sub></> }

function Expression({ coefficients, quantities }) {
  const terms = coefficients.map((value, index) => ({ value, index }))
    .filter(({ value }) => quantities || value !== 0)
  if (!terms.length) return '0'
  return terms.map(({ value, index }, position) => {
    const negative = value < 0
    const magnitude = Number.isFinite(value) ? mathNumber(Math.abs(value)) : '?'
    return <span className="or-math-term" key={index}>
      {position ? negative ? ' − ' : ' + ' : negative ? '−' : ''}
      {quantities ? <>{magnitude}({resultNumber(quantities[index])})</> :
        <>{magnitude !== '1' && magnitude}<Var index={index} /></>}
    </span>
  })
}

function Constraint({ row }) {
  return <div className="or-equation">
    {row.direction === 'range' && <>{mathNumber(row.lower)} ≤ </>}
    <Expression coefficients={row.coefficients} />
    {row.direction === 'lower' && <> ≥ {mathNumber(row.lower)}</>}
    {(row.direction === 'upper' || row.direction === 'range') && <> ≤ {mathNumber(row.upper)}</>}
    {row.direction === 'equal' && <> = {mathNumber(row.upper)}</>}
    {row.direction === 'missing' && <span className="or-math-missing"> · enter a bound</span>}
  </div>
}

function Domain({ variable, index }) {
  return <span className="or-math-term">
    <Var index={index} /> ∈ {variable.integer ? 'ℤ' : 'ℝ'}
    {variable.lower !== null && variable.upper !== null && variable.lower === variable.upper ?
      <>, <Var index={index} /> = {mathNumber(variable.lower)}</> :
      variable.lower !== null || variable.upper !== null ? <>, {variable.lower !== null && <>{mathNumber(variable.lower)} ≤ </>}
        <Var index={index} />{variable.upper !== null && <> ≤ {mathNumber(variable.upper)}</>}</> :
        <> (no variable bounds)</>}
  </span>
}

function Symbolic({ linear }) {
  return <div className="or-symbolic" aria-label="Symbolic formulation">
    {linear ? <>
      <div className="or-equation"><i>Z</i> = <span className="or-sum">∑<sub>j</sub></span> <i>c</i><sub>j</sub><i>x</i><sub>j</sub></div>
      <p>Each constraint bounds the row expression <span className="or-math-term">∑<sub>j</sub> <i>a</i><sub>ij</sub><i>x</i><sub>j</sub></span>. Each variable has its own domain and bounds.</p>
    </> : <>
      <div className="or-equation">
        <span className="or-math-term"><i>Z</i> = ∑<sub>k∈E</sub> <i>c</i><sub>k</sub><i>x</i><sub>k</sub></span>
        <span className="or-math-term">∑<sub>k∈Eᵢ</sub> <i>x</i><sub>k</sub> ≤ <i>s</i><sub>i</sub></span>
        <span className="or-math-term">∑<sub>k∈Eⱼ</sub> <i>x</i><sub>k</sub> = <i>d</i><sub>j</sub></span>
      </div>
      <p><i>E</i> contains the eligible pairs. <i>E</i><sub>i</sub> contains pairs leaving source <i>i</i>, and <i>E</i><sub>j</sub> contains pairs serving demand <i>j</i>.</p>
    </>}
  </div>
}

function LinearFormulation({ model, evaluation }) {
  const linear = model.type === 'LINEAR'
  const direction = model.goal === 'MINIMIZE' ? 'Minimize' : 'Maximize'
  return <>
    <Symbolic linear={linear} />
    <div className="or-math-objective">
      <h3>{direction} the objective</h3>
      <div className="or-equation" data-formula="objective">
        <i>Z</i> = {model.variables.length ? <Expression coefficients={model.variables.map(row => row.objective)} /> : '?'}
        {model.objectiveUnit && <small className="or-math-unit">{model.objectiveUnit}</small>}
      </div>
      {evaluation && <Substitution evaluation={evaluation} unit={model.objectiveUnit}>
        <i>Z</i> = <Expression coefficients={evaluation.terms.map(row => row.coefficient)}
          quantities={evaluation.terms.map(row => row.quantity)} />
      </Substitution>}
    </div>
    <div className="or-math-columns">
      <section>
        <h3>Decision variables</h3>
        <p>{model.quantityUnit && <>Quantities in {model.quantityUnit}. </>}ℝ continuous · ℤ integer.</p>
        {model.variables.length ? <dl className="or-math-list">{model.variables.map((row, index) => <div key={index} data-formula="variable">
          <dt>{linear ? row.name || `Variable ${index + 1}` : `${row.source || '?'} → ${row.demand || '?'}`}</dt>
          <dd><Domain variable={row} index={index} /></dd>
        </div>)}</dl> : <p>Add a variable to define its meaning and domain.</p>}
      </section>
      <section>
        <h3>Subject to</h3>
        {model.constraints.length ? <dl className="or-math-list">{model.constraints.map((row, index) => <div key={index} data-formula="constraint">
          <dt>{row.family ? `${row.family} · ${row.name || '?'}` : row.name || `Constraint ${index + 1}`}</dt>
          <dd><Constraint row={row} /></dd>
        </div>)}</dl> : <p>{linear ? 'Only the variable domains and bounds apply.' : 'Add supply and demand rows.'}</p>}
      </section>
    </div>
  </>
}

function Fraction({ top, bottom }) {
  return <span className="or-fraction"><span>{top}</span><span>{bottom}</span></span>
}

function Root({ children }) {
  return <span className="or-root"><span>√</span><span>{children}</span></span>
}

function Substitution({ children, unit, evaluation }) {
  return <div className="or-math-solved" id="or-objective-evaluation" data-formula="evaluation" tabIndex={-1}>
    <span>{evaluation.status === 'OPTIMAL' ? 'At the optimal solution' : 'At the verified feasible solution'}</span>
    <div className="or-equation">{children} = <strong>{unit && <>{unit} </>}{resultNumber(evaluation.value)}</strong></div>
  </div>
}

function EoqFormulation({ model, evaluation }) {
  const { annualDemand: demand, orderingCost: ordering, annualHoldingCost: holding, wholeUnits } = model
  return <>
    <div className="or-math-columns">
      <section className="or-math-objective">
        <h3>Minimize the annual relevant cost</h3>
        <div className="or-equation" data-formula="objective">
          <i>C</i>(<i>Q</i>) = <Fraction top={<><i>D</i><i>S</i></>} bottom={<i>Q</i>} />
          {' + '}<Fraction top={<><i>H</i><i>Q</i></>} bottom="2" />
        </div>
        <p>Annual ordering cost is <i>DS</i>/<i>Q</i>. Annual holding cost is <i>HQ</i>/2. Purchase cost is excluded.</p>
        <div className="or-equation" data-formula="eoq-cost">
          <i>C</i>(<i>Q</i>) = <Fraction top={`${mathNumber(demand)} × ${mathNumber(ordering)}`} bottom={<i>Q</i>} />
          {' + '}<Fraction top={<>{mathNumber(holding)} × <i>Q</i></>} bottom="2" />
        </div>
        {evaluation && <Substitution evaluation={evaluation} unit={model.objectiveUnit}>
          <i>C</i>({resultNumber(evaluation.quantity)}) = <Fraction
            top={`${mathNumber(demand)} × ${mathNumber(ordering)}`} bottom={resultNumber(evaluation.quantity)} />
          {' + '}<Fraction top={`${mathNumber(holding)} × ${resultNumber(evaluation.quantity)}`} bottom="2" />
        </Substitution>}
        {evaluation && <p>Verified annual cost in {model.objectiveUnit} per year.</p>}
      </section>
      <section>
        <h3>Order quantity and assumptions</h3>
        <dl className="or-math-list">
          <div><dt><i>Q</i></dt><dd>Order size in {model.quantityUnit || 'quantity units'} · {wholeUnits ? 'positive integer (ℤ)' : 'positive real (ℝ)'}</dd></div>
          <div><dt><i>D</i></dt><dd>Annual demand · {mathNumber(demand)}</dd></div>
          <div><dt><i>S</i></dt><dd>Ordering cost per order · {mathNumber(ordering)}</dd></div>
          <div><dt><i>H</i></dt><dd>Annual holding cost per unit · {mathNumber(holding)}</dd></div>
        </dl>
        <div className="or-equation" data-formula="eoq-root">
          <i>Q</i><sup>*</sup><sub>continuous</sub> = <Root><Fraction
            top={<>2<i>D</i><i>S</i></>} bottom={<i>H</i>} /></Root>
          {' = '}<Root><Fraction top={`2 × ${mathNumber(demand)} × ${mathNumber(ordering)}`}
            bottom={mathNumber(holding)} /></Root>
          {model.continuous != null && <> ≈ {resultNumber(model.continuous)}</>}
        </div>
        {wholeUnits && <p>Let <i>n</i> = max(1, ⌊<i>Q</i><sup>*</sup><sub>continuous</sub>⌋). Compare annual costs at <i>n</i> and <i>n</i> + 1. A tie selects <i>n</i>.</p>}
        {evaluation && <p><strong>Verified order size</strong> {resultNumber(evaluation.quantity)} {model.quantityUnit}</p>}
        <p>EOQ uses an analytical cost model with constant demand and costs.</p>
      </section>
    </div>
  </>
}

export function MathematicalFormulation({ model, result }) {
  const evaluation = solvedEvaluation(model, result)
  return <section className="panel or-formulation" aria-labelledby="or-formulation-heading">
    <header className="or-panel-heading">
      <div><h2 id="or-formulation-heading">Mathematical formulation</h2><p>{model.title} · {model.type === 'EOQ' ? 'Analytical model' : 'Linear optimization'}</p></div>
    </header>
    {!!model.issues.length && <div className="or-warning or-formulation-warning" role="status">
      <strong>Inputs need attention</strong><span> Question marks indicate missing or unreadable values.</span>
      <ul>{model.issues.slice(0, 5).map(issue => <li key={issue}>{issue}</li>)}</ul>
      {model.issues.length > 5 && <span>And {model.issues.length - 5} more input issues.</span>}
    </div>}
    {model.baselineIssue && <p className="or-warning">{model.baselineIssue} The baseline is checked separately from the optimization.</p>}
    {model.type === 'EOQ' ? <EoqFormulation model={model} evaluation={evaluation} /> :
      <LinearFormulation model={model} evaluation={evaluation} />}
  </section>
}
