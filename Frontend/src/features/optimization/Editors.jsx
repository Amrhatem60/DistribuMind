import { useI18n } from '../../i18n/LocaleProvider'
import { Plus, Trash2 } from 'lucide-react'
import {
  allocationLabels, constraintRow, demandRow, renameAllocationRow, routeRow, sourceRow, variableRow,
} from './scenarios'

export function Field({ label, value, onChange, numeric = false, required = true, placeholder }) {
  return <input aria-label={label} type={numeric ? 'number' : 'text'} step={numeric ? 'any' : undefined}
    maxLength={numeric ? undefined : 80} required={required} value={value} placeholder={placeholder}
    onChange={event => onChange(event.target.value)} />
}

function Select({ label, options, value, onChange }) {
  const {t:localizeUi}=useI18n('biSuite')
  return <select aria-label={label} value={value} required onChange={event => onChange(event.target.value)}>
    <option value="">{localizeUi("Choose…")}</option>
    {options.map(option => <option key={option} value={option}>{option}</option>)}
  </select>
}

function EditorTable({ title, headers, rows, add, remove, noun, limit, render }) {
  const {t:bt}=useI18n('biSuite')
  return <section className="or-editor">
    <header><h3>{bt(title)}</h3><button type="button" className="secondary-button small-button"
      disabled={rows.length >= limit} onClick={add}><Plus size={15} aria-hidden="true" />{bt("Add")+" "}{bt(noun)}</button></header>
    <div className="table-scroll" role="region" aria-label={bt(title)} tabIndex={0}>
      <table className="data-table">
        <thead><tr>{headers.map((label, index) => <th scope="col" key={index}>{bt(label)}</th>)}<th scope="col">{bt("Remove")}</th></tr></thead>
        <tbody>{rows.length ? rows.map((row, index) => <tr key={index}>
          {render(row, index)}
          <td><button type="button" className="icon-button" aria-label={`Remove ${noun} ${index + 1}`}
            onClick={() => remove(index)}><Trash2 size={16} aria-hidden="true" /></button></td>
        </tr>) : <tr><td className="empty-cell" colSpan={headers.length + 1}>{bt("No")+" "}{title.toLowerCase()}{" "+bt("added.")}</td></tr>}</tbody>
      </table>
    </div>
  </section>
}

function replace(rows, index, row) {
  return rows.map((current, position) => position === index ? row : current)
}

function without(rows, index) {
  return rows.filter((_, position) => position !== index)
}

function Cell({ row, index, field, label, update, numeric = true, required = true }) {
  return <td><Field label={`${label} ${index + 1}`} value={row[field]} numeric={numeric} required={required}
    onChange={value => update({ ...row, [field]: value })} /></td>
}

export function LinearEditor({ scenario, change, advanced=false }) {
  const {t:bt}=useI18n('biSuite')
  const { variables, constraints, compare } = scenario
  return <>
    <p className="or-hint">{bt("Blank bounds are open. Enter zero for an unused variable in a constraint or baseline.")}</p>
    <EditorTable title={advanced?bt("Decision variables"):bt("Products or activities")} rows={variables} noun={advanced?'variable':'product'} limit={120}
      headers={['Name',advanced?'Objective coefficient':scenario.goal==='MAXIMIZE'?'Unit contribution':'Unit cost',
        advanced?'Lower bound':'Minimum quantity',advanced?'Upper bound':'Maximum quantity',advanced?'Domain':'Quantity type', ...(compare ? ['Baseline quantity'] : [])]}
      add={() => change({ variables: [...variables, variableRow()],
        constraints: constraints.map(row => ({ ...row, coefficients: [...row.coefficients, ''] })) })}
      remove={index => change({ variables: without(variables, index),
        constraints: constraints.map(row => ({ ...row, coefficients: without(row.coefficients, index) })) })}
      render={(row, index) => {
        const update = value => change({ variables: replace(variables, index, value) })
        return <>
          <Cell row={row} index={index} field="name" label="Variable name" numeric={false} update={update} />
          <Cell row={row} index={index} field="objective" label="Objective coefficient" update={update} />
          <Cell row={row} index={index} field="lower" label="Variable lower bound" required={false} update={update} />
          <Cell row={row} index={index} field="upper" label="Variable upper bound" required={false} update={update} />
          <td><select aria-label={`Variable domain ${index + 1}`} value={row.integer ? 'whole' : 'continuous'}
            onChange={event => update({ ...row, integer: event.target.value === 'whole' })}>
            <option value="continuous">{bt("Continuous")}</option><option value="whole">{bt("Integer")}</option>
          </select></td>
          {compare && <Cell row={row} index={index} field="baseline" label="Variable baseline quantity" update={update} />}
        </>
      }} />
    <EditorTable title={advanced?'Constraints':bt("Resource requirements and limits")} rows={constraints} noun={advanced?'constraint':'resource'} limit={80}
      headers={[advanced?'Constraint':'Resource', ...variables.map((row, index) => row.name || `Product ${index + 1}`),
        advanced?'Lower bound':'Minimum use',advanced?'Upper bound':'Available capacity']}
      add={() => change({ constraints: [...constraints, constraintRow(variables.length)] })}
      remove={index => change({ constraints: without(constraints, index) })}
      render={(row, index) => {
        const update = value => change({ constraints: replace(constraints, index, value) })
        return <>
          <Cell row={row} index={index} field="name" label="Constraint name" numeric={false} update={update} />
          {row.coefficients.map((coefficient, column) => <td key={column}><Field numeric value={coefficient}
            label={`Constraint ${index + 1} coefficient for ${variables[column].name || `variable ${column + 1}`}`}
            onChange={value => update({ ...row, coefficients: replace(row.coefficients, column, value) })} /></td>)}
          <Cell row={row} index={index} field="lower" label="Constraint lower bound" required={false} update={update} />
          <Cell row={row} index={index} field="upper" label="Constraint upper bound" required={false} update={update} />
        </>
      }} />
  </>
}

export function AllocationEditor({ scenario, change }) {
  const {t:bt}=useI18n('biSuite')
  const [sources, capacity, demands, lanes] = allocationLabels[scenario.type]
  const sections = [
    { key: 'sources', title: sources, label: capacity, field: 'capacity', noun: 'source', make: sourceRow, link: 'source' },
    { key: 'demands', title: demands, label: 'Required quantity', field: 'quantity', noun: 'demand', make: demandRow, link: 'demand' },
  ]
  return <>
    <div className="or-paired">{sections.map(({ key, title, label, field, noun, make, link }) =>
      <EditorTable key={key} title={title} headers={['Name', label]} rows={scenario[key]} noun={noun} limit={30}
        add={() => change({ [key]: [...scenario[key], make()] })}
        remove={index => change({
          [key]: without(scenario[key], index),
          routes: scenario.routes.map(row => row[link] === scenario[key][index].name ? { ...row, [link]: '' } : row),
        })}
        render={(row, index) => <>
          <td><Field value={row.name} label={`${noun === 'source' ? 'Source' : 'Demand'} name ${index + 1}`}
            onChange={name => change(renameAllocationRow(scenario, key, index, name))} /></td>
          <Cell row={row} index={index} field={field} label={label}
            update={value => change({ [key]: replace(scenario[key], index, value) })} />
        </>} />)}
    </div>
    <p className="or-hint">{bt("List each eligible pair with an explicit unit cost.")+" "}{scenario.compare && ' Enter zero for unused lanes in the baseline.'}</p>
    <EditorTable title={lanes} rows={scenario.routes} noun="lane" limit={120}
      headers={['Label', 'Source', 'Demand', 'Unit cost', ...(scenario.compare ? ['Baseline quantity'] : [])]}
      add={() => change({ routes: [...scenario.routes, routeRow()] })}
      remove={index => change({ routes: without(scenario.routes, index) })}
      render={(row, index) => {
        const update = value => change({ routes: replace(scenario.routes, index, value) })
        return <>
          <Cell row={row} index={index} field="name" label="Lane label" numeric={false} update={update} />
          {['source', 'demand'].map((key, column) => <td key={key}><Select label={`Lane ${key} ${index + 1}`}
            options={[...new Set(scenario[sections[column].key].map(item => item.name).filter(Boolean))]}
            value={row[key]} onChange={value => update({ ...row, [key]: value })} /></td>)}
          <Cell row={row} index={index} field="unitCost" label={bt("Unit cost")} update={update} />
          {scenario.compare && <Cell row={row} index={index} field="baseline" label="Lane baseline quantity" update={update} />}
        </>
      }} />
  </>
}

export function EoqEditor({ scenario, change }) {
  const {t:bt}=useI18n('biSuite')
  const fields = [
    ['annualDemand', 'Annual demand'],
    ['orderingCost', 'Ordering cost per order'],
    ['annualHoldingCost', 'Annual holding cost per unit'],
    ...(scenario.compare ? [['baselineQuantity', 'Baseline order quantity']] : []),
  ]
  return <>
    <p className="or-hint">{bt("Use the same currency for both costs and the same quantity unit for demand and holding cost.")}</p>
    <div className="or-fields">{fields.map(([key, label]) => <label key={key}>{bt(label)}
      <Field label={label} numeric value={scenario[key]} onChange={value => change({ [key]: value })} />
    </label>)}</div>
  </>
}
