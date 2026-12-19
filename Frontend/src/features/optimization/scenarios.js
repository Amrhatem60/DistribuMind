export const models = {
  LINEAR: ['Linear programming', 'Optimize a linear objective with variable bounds and constraints.'],
  TRANSPORTATION: ['Transportation', 'Meet destination demand at minimum shipping cost.'],
  WAREHOUSE: ['Warehouse allocation', 'Use available stock to meet demand across eligible warehouses.'],
  RESOURCE: ['Resource allocation', 'Meet requirements using eligible providers with limited capacity.'],
  EOQ: ['Economic order quantity', 'Balance annual ordering and holding costs for a single item.'],
}

export const allocationLabels = {
  TRANSPORTATION: ['Origins', 'Supply', 'Destinations', 'Shipping lanes'],
  WAREHOUSE: ['Warehouses', 'Available stock', 'Demand points', 'Fulfillment lanes'],
  RESOURCE: ['Resource providers', 'Capacity', 'Requirements', 'Eligible assignments'],
}

export const variableRow = () => ({ name: '', objective: '', lower: '0', upper: '', integer: false, baseline: '' })
export const sourceRow = () => ({ name: '', capacity: '' })
export const demandRow = () => ({ name: '', quantity: '' })
export const routeRow = () => ({ name: '', source: '', demand: '', unitCost: '', baseline: '' })
export const constraintRow = count => ({ name: '', coefficients: Array(count).fill(''), lower: '', upper: '' })

export function emptyScenario(type) {
  const common = { type, quantityUnit: '', objectiveUnit: '', demo: false, compare: false }
  if (type === 'LINEAR') return { ...common, goal: 'MAXIMIZE', variables: [variableRow()], constraints: [] }
  if (type === 'EOQ') return {
    ...common, annualDemand: '', orderingCost: '', annualHoldingCost: '', wholeUnits: false, baselineQuantity: '',
  }
  return { ...common, integer: true, sources: [sourceRow()], demands: [demandRow()], routes: [routeRow()] }
}

export function demoScenario(type) {
  const common = { ...emptyScenario(type), quantityUnit: 'units', objectiveUnit: 'EGP', demo: true, compare: true }
  if (type === 'EOQ') return {
    ...common, annualDemand: '10000', orderingCost: '100', annualHoldingCost: '2', baselineQuantity: '500',
  }
  if (type === 'LINEAR') return {
    ...common,
    variables: [
      { ...variableRow(), name: 'Standard kits', objective: '30', integer: true, baseline: '10' },
      { ...variableRow(), name: 'Premium kits', objective: '50', integer: true, baseline: '0' },
    ],
    constraints: [
      { name: 'Assembly hours', coefficients: ['1', '2'], lower: '', upper: '16' },
      { name: 'Packaging slots', coefficients: ['1', '1'], lower: '', upper: '10' },
    ],
  }
  const examples = {
    TRANSPORTATION: [['Cairo', 200, 5, 0], ['Giza', 400, 7, 0], ['Alexandria', 1000, 12, 500]],
    WAREHOUSE: [['North warehouse', 80, 2, 0], ['Central warehouse', 160, 4, 120]],
    RESOURCE: [['Internal team', 24, 60, 0], ['Contract team', 48, 95, 40]],
  }
  const [destination, quantity] = {
    TRANSPORTATION: ['Customer hub', 500], WAREHOUSE: ['Retail orders', 120], RESOURCE: ['Packing shift', 40],
  }[type]
  const rows = examples[type]
  return {
    ...common,
    quantityUnit: type === 'RESOURCE' ? 'hours' : 'units',
    sources: rows.map(([name, capacity]) => ({ name, capacity: String(capacity) })),
    demands: [{ name: destination, quantity: String(quantity) }],
    routes: rows.map(([source, , unitCost, baseline]) => ({
      name: source, source, demand: destination, unitCost: String(unitCost), baseline: String(baseline),
    })),
  }
}

function number(value) {
  return value === '' ? null : Number(value)
}

function baseline(rows) {
  return Object.fromEntries(rows.map(row => [row.name.trim(), number(row.baseline)]))
}

export function solvePayload(scenario) {
  const { type, compare, quantityUnit, objectiveUnit } = scenario
  const unit = objectiveUnit.trim()
  const common = { type, quantityUnit: quantityUnit.trim(), objectiveUnit: type === 'LINEAR' ? unit : unit.toUpperCase() }
  if (type === 'EOQ') return {
    ...common,
    eoq: {
      annualDemand: number(scenario.annualDemand),
      orderingCost: number(scenario.orderingCost),
      annualHoldingCost: number(scenario.annualHoldingCost),
      wholeUnits: scenario.wholeUnits,
      baselineQuantity: compare ? number(scenario.baselineQuantity) : null,
    },
  }
  if (type === 'LINEAR') return {
    ...common,
    baseline: compare ? baseline(scenario.variables) : null,
    linear: {
      goal: scenario.goal,
      variables: scenario.variables.map(row => ({
        name: row.name.trim(), objective: number(row.objective), lower: number(row.lower),
        upper: number(row.upper), integer: row.integer,
      })),
      constraints: scenario.constraints.map(row => ({
        name: row.name.trim(), coefficients: row.coefficients.map(number),
        lower: number(row.lower), upper: number(row.upper),
      })),
    },
  }
  return {
    ...common,
    baseline: compare ? baseline(scenario.routes) : null,
    allocation: {
      integer: scenario.integer,
      sources: scenario.sources.map(row => ({ name: row.name.trim(), capacity: number(row.capacity) })),
      demands: scenario.demands.map(row => ({ name: row.name.trim(), quantity: number(row.quantity) })),
      routes: scenario.routes.map(row => ({
        name: row.name.trim(), source: row.source.trim(), demand: row.demand.trim(), unitCost: number(row.unitCost),
      })),
    },
  }
}

export function renameAllocationRow(scenario, key, index, name) {
  const previous = scenario[key][index].name
  const other = scenario[key].some((row, position) => position !== index && row.name === previous)
  const link = key === 'sources' ? 'source' : 'demand'
  return {
    ...scenario,
    [key]: scenario[key].map((row, position) => position === index ? { ...row, name } : row),
    routes: previous && !other
      ? scenario.routes.map(route => route[link] === previous ? { ...route, [link]: name } : route)
      : scenario.routes,
  }
}
