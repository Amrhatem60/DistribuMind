import { models } from './scenarios.js'

export function numberIssue(value, label, { required = true, min = -1e9, whole = false, positive = false } = {}) {
  if (value === null && !required) return null
  if (value === null) return label + ' is missing.'
  if (!Number.isFinite(value)) return label + ' must be a valid number.'
  const [mantissa, exponent = '0'] = String(value).split('e')
  const scale = (mantissa.split('.')[1]?.length ?? 0) - Number(exponent)
  if (Math.abs(value) > 1e9 || scale > 6) {
    return label + ' must be within ±1 billion with at most six decimal places.'
  }
  if (positive && value <= 0) return label + ' must be greater than zero.'
  if (value < min) return label + ' must be nonnegative.'
  if (whole && !Number.isInteger(value)) return label + ' must be a whole number.'
  return null
}

const optional = { required: false }
const nonnegative = { min: 0 }
const positive = { positive: true }

function labelIssue(value, label) {
  const containsControl = [...value].some(character => {
    const code = character.codePointAt(0)
    return code <= 31 || (code >= 127 && code <= 159)
  })
  return !value || value.length > 80 || containsControl
    ? label + ' must have between 1 and 80 valid characters.' : null
}

function labels(rows, label) {
  const names = new Set()
  return rows.map((row, index) => {
    const issue = labelIssue(row.name, label + ' ' + (index + 1))
    if (issue) return issue
    if (names.has(row.name)) return 'Duplicate ' + label.toLowerCase() + ' name: ' + row.name + '.'
    names.add(row.name)
    return null
  })
}

function bounds(lower, upper, label, required) {
  return [
    numberIssue(lower, label + ' lower bound', optional),
    numberIssue(upper, label + ' upper bound', optional),
    required && lower === null && upper === null ? label + ' needs at least one bound.' : null,
    lower !== null && upper !== null && lower > upper ? label + ' has a lower bound above its upper bound.' : null,
  ]
}

function modelFromAllocation(type, allocation) {
  const { sources, demands, routes, integer } = allocation
  const validSources = new Set(sources.map(row => row.name).filter(Boolean))
  const validDemands = new Set(demands.map(row => row.name).filter(Boolean))
  const pairs = new Set()
  const issues = [
    !sources.length && 'Add at least one source.',
    !demands.length && 'Add at least one demand.',
    !routes.length && 'Add at least one eligible pair.',
    ...labels(sources, 'Source'), ...labels(demands, 'Demand'), ...labels(routes, 'Eligible pair'),
  ]
  const variables = routes.map((route, index) => {
    const sourceValid = validSources.has(route.source)
    const demandValid = validDemands.has(route.demand)
    if (!sourceValid || !demandValid) {
      issues.push('Eligible pair ' + (index + 1) + ' needs a listed source and demand.')
    } else {
      const key = JSON.stringify([route.source, route.demand])
      if (pairs.has(key)) issues.push('Each eligible source–demand pair must be unique.')
      pairs.add(key)
    }
    issues.push(numberIssue(route.unitCost, 'Unit cost ' + (index + 1), nonnegative))
    return { ...route, objective: route.unitCost, lower: 0, upper: null, integer }
  })
  const quantities = { min: 0, whole: integer }
  const constraints = [
    ...sources.map((source, index) => {
      issues.push(numberIssue(source.capacity, 'Capacity ' + (index + 1), quantities))
      return {
        name: source.name, family: 'Supply', direction: 'upper', lower: null, upper: source.capacity,
        coefficients: routes.map(route => validSources.has(route.source) && source.name ? Number(route.source === source.name) : null),
      }
    }),
    ...demands.map((demand, index) => {
      issues.push(numberIssue(demand.quantity, 'Demand quantity ' + (index + 1), quantities))
      return {
        name: demand.name, family: 'Demand', direction: 'equal', lower: demand.quantity, upper: demand.quantity,
        coefficients: routes.map(route => validDemands.has(route.demand) && demand.name ? Number(route.demand === demand.name) : null),
      }
    }),
  ]
  return { type, goal: 'MINIMIZE', variables, constraints, issues }
}

function modelFromLinear(linear) {
  const { variables, constraints, goal } = linear
  const issues = [!variables.length && 'Add at least one decision variable.',
    ...labels(variables, 'Variable'), ...labels(constraints, 'Constraint')]
  variables.forEach((row, index) => {
    const label = 'Variable ' + (index + 1)
    issues.push(numberIssue(row.objective, label + ' objective coefficient'), ...bounds(row.lower, row.upper, label, false))
  })
  return {
    type: 'LINEAR', goal, variables, issues,
    constraints: constraints.map((row, index) => {
      const label = 'Constraint ' + (index + 1)
      issues.push(...bounds(row.lower, row.upper, label, true))
      const coefficients = variables.map((_, column) => row.coefficients[column] ?? null)
      issues.push(...coefficients.map((value, column) =>
        numberIssue(value, label + ' coefficient for x' + (column + 1))))
      const direction = row.lower === null ? row.upper === null ? 'missing' : 'upper'
        : row.upper === null ? 'lower' : row.lower === row.upper ? 'equal' : 'range'
      return { ...row, coefficients, direction }
    }),
  }
}

export function formulation(payload) {
  const { type, quantityUnit, objectiveUnit } = payload
  const unitIssues = [labelIssue(quantityUnit, 'Quantity unit'), labelIssue(objectiveUnit, 'Objective unit')]
  if (objectiveUnit && type !== 'LINEAR' && !/^[A-Z]{3}$/.test(objectiveUnit)) {
    unitIssues.push('Enter a three-letter currency code, such as EGP.')
  }
  let model
  if (type === 'EOQ') {
    const { annualDemand, orderingCost, annualHoldingCost, wholeUnits, baselineQuantity } = payload.eoq
    const issues = [
      numberIssue(annualDemand, 'Annual demand', positive),
      numberIssue(orderingCost, 'Ordering cost', positive),
      numberIssue(annualHoldingCost, 'Annual holding cost', positive),
    ]
    const continuous = issues.some(Boolean) ? null : Math.sqrt(2 * annualDemand * orderingCost / annualHoldingCost)
    const baselineIssue = baselineQuantity === null ? null
      : numberIssue(baselineQuantity, 'EOQ baseline quantity', { ...positive, whole: wholeUnits })
    model = { type, goal: 'MINIMIZE', annualDemand, orderingCost, annualHoldingCost, wholeUnits,
      continuous, baselineIssue, issues }
  } else {
    model = payload.linear ? modelFromLinear(payload.linear) : modelFromAllocation(type, payload.allocation)
    if (payload.baseline) {
      model.baselineIssue = model.variables.map((row, index) =>
        numberIssue(payload.baseline[row.name], 'Baseline quantity ' + (index + 1))).find(Boolean)
    }
  }
  return { ...model, title: models[type][0], objectiveUnit, quantityUnit,
    issues: [...new Set([...unitIssues, ...model.issues].filter(Boolean))] }
}

export function solvedEvaluation(model, result) {
  if (model.issues.length || !result || !['OPTIMAL', 'FEASIBLE'].includes(result.status) || result.objective == null) return null
  if (model.type === 'EOQ') {
    const quantity = result.assignments[0]?.quantity
    return quantity > 0 ? { quantity, value: result.objective, status: result.status } : null
  }
  if (result.assignments.length !== model.variables.length || result.assignments.some((row, index) =>
    row.name !== model.variables[index].name || row.unitValue !== model.variables[index].objective)) return null
  return { terms: result.assignments.map(row => ({ coefficient: row.unitValue, quantity: row.quantity })),
    value: result.objective, status: result.status }
}
