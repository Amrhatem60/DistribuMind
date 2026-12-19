import assert from 'node:assert/strict'
import test from 'node:test'
import { formulation, solvedEvaluation } from './formulation.js'
import { constraintRow, demoScenario, emptyScenario, solvePayload, variableRow } from './scenarios.js'

const make = scenario => formulation(solvePayload(scenario))

for (const [type, costs, capacities, demand] of [
  ['TRANSPORTATION', [5, 7, 12], [200, 400, 1000], 500],
  ['WAREHOUSE', [2, 4], [80, 160], 120],
  ['RESOURCE', [60, 95], [24, 48], 40],
]) {
  test(type + ' creates one variable per eligible pair, supply ceilings and exact demand', () => {
    const scenario = demoScenario(type)
    const model = make(scenario)
    assert.deepEqual(model.issues, [])
    assert.equal(model.goal, 'MINIMIZE')
    assert.deepEqual(model.variables.map(row => row.objective), costs)
    assert.ok(model.variables.every(row => row.lower === 0 && row.upper === null && row.integer))
    for (const [index, capacity] of capacities.entries()) {
      const row = model.constraints[index]
      assert.equal(row.direction, 'upper')
      assert.equal(row.upper, capacity)
      assert.deepEqual(row.coefficients, costs.map((_, position) => Number(index === position)))
    }
    assert.deepEqual(model.constraints.at(-1), {
      name: scenario.demands[0].name, family: 'Demand', direction: 'equal', lower: demand,
      upper: demand, coefficients: costs.map(() => 1),
    })
  })
}

test('allocation changes real route membership and capacities, including unconnected valid rows', () => {
  const scenario = demoScenario('TRANSPORTATION')
  scenario.sources[0].capacity = '125.5'
  scenario.integer = false
  scenario.demands.push({ name: 'Other', quantity: '70' })
  scenario.routes[0].demand = 'Other'
  scenario.routes[0].unitCost = '4.25'
  scenario.routes.splice(1, 1)
  let model = make(scenario)
  assert.equal(model.variables.length, 2)
  assert.equal(model.variables[0].objective, 4.25)
  assert.equal(model.variables[0].integer, false)
  assert.equal(model.constraints[0].upper, 125.5)
  assert.deepEqual(model.constraints[1].coefficients, [0, 0])
  assert.deepEqual(model.constraints.at(-1).coefficients, [1, 0])
  assert.equal(model.constraints.at(-1).upper, 70)
  scenario.sources.shift()
  model = make(scenario)
  assert.ok(model.issues.some(issue => issue.includes('listed source')))
  assert.equal(model.constraints[0].coefficients[0], null)
})

test('linear keeps exact goal, sign, free and fixed variables and all constraint directions', () => {
  const scenario = demoScenario('LINEAR')
  scenario.variables = [
    { ...scenario.variables[0], lower: '', upper: '', objective: '-2.5', integer: false },
    { ...scenario.variables[1], lower: '-5', upper: '-5' },
  ]
  scenario.constraints = [
    { name: 'Range', lower: '-7', upper: '3', coefficients: ['-3', '2'] },
    { name: 'At least', lower: '2', upper: '', coefficients: ['0', '1'] },
    { name: 'Exact', lower: '4', upper: '4', coefficients: ['1', '5'] },
    { name: 'At most', lower: '', upper: '8', coefficients: ['1', '0'] },
  ]
  const model = make(scenario)
  assert.equal(model.goal, 'MAXIMIZE')
  assert.equal(make({ ...scenario, goal: 'MINIMIZE' }).goal, 'MINIMIZE')
  assert.deepEqual(model.constraints.map(row => row.direction), ['range', 'lower', 'equal', 'upper'])
  assert.deepEqual(model.constraints[0].coefficients, [-3, 2])
  assert.deepEqual(model.variables.map(row => [row.objective, row.integer, row.lower, row.upper]),
    [[-2.5, false, null, null], [50, true, -5, -5]])
  assert.deepEqual(model.issues, [])
})

test('blank coefficients remain unknown when adding dimensions, and explicit zero is valid', () => {
  const scenario = demoScenario('LINEAR')
  scenario.variables.push({ ...variableRow(), name: 'Spare', objective: '0', baseline: '0' })
  scenario.constraints.forEach(row => row.coefficients.push(''))
  scenario.constraints.push({ ...constraintRow(3), name: 'New constraint', upper: '1' })
  let model = make(scenario)
  assert.ok(model.issues.some(issue => issue.includes('coefficient for x3 is missing')))
  assert.equal(model.constraints[0].coefficients[2], null)
  assert.equal(model.variables[2].objective, 0)
  scenario.variables.pop()
  scenario.constraints = scenario.constraints.slice(0, 2).map(row => ({ ...row, coefficients: row.coefficients.slice(0, 2) }))
  model = make(scenario)
  assert.deepEqual(model.issues, [])
  assert.equal(model.constraints.length, 2)
})

test('marks invalid bounds, objective, demands and EOQ parameters', () => {
  const scenario = demoScenario('LINEAR')
  scenario.variables[0].objective = '0.0000001'
  scenario.variables[0].upper = '-1'
  assert.match(make(scenario).issues.join(' '), /six decimal|lower bound above/)
  assert.ok(make(emptyScenario('TRANSPORTATION')).issues.length)
  const allocation = demoScenario('RESOURCE')
  allocation.demands[0].quantity = '0.5'
  assert.ok(make(allocation).issues.some(issue => issue.includes('whole number')))
  assert.equal(make({ ...demoScenario('EOQ'), orderingCost: '0' }).continuous, null)
})

test('EOQ retains parameter substitution and authoritative annual cost and quantity', () => {
  const model = make(demoScenario('EOQ'))
  assert.equal(model.continuous, 1000)
  assert.deepEqual([model.annualDemand, model.orderingCost, model.annualHoldingCost], [10000, 100, 2])
  assert.deepEqual(solvedEvaluation(model, { status: 'OPTIMAL', objective: 2000, assignments: [{ quantity: 1000 }] }),
    { quantity: 1000, value: 2000, status: 'OPTIMAL' })
  assert.equal(make({ ...demoScenario('EOQ'), wholeUnits: true, annualDemand: '2', orderingCost: '3', annualHoldingCost: '5' }).continuous,
    Math.sqrt(12 / 5))
})

test('objective substitution uses verified quantities and objective without assuming optimality', () => {
  const scenario = demoScenario('TRANSPORTATION')
  const result = {
    status: 'OPTIMAL', objective: 3100,
    assignments: scenario.routes.map((row, index) => ({
      name: row.name, quantity: [200, 300, 0][index], unitValue: Number(row.unitCost),
    })),
  }
  assert.deepEqual(solvedEvaluation(make(scenario), result).terms.map(row => [row.coefficient, row.quantity]),
    [[5, 200], [7, 300], [12, 0]])
  assert.equal(solvedEvaluation(make(scenario), { ...result, status: 'FEASIBLE' }).status, 'FEASIBLE')
  assert.equal(solvedEvaluation(make(scenario), { ...result, status: 'INFEASIBLE' }), null)
  scenario.routes[0].unitCost = '6'
  assert.equal(solvedEvaluation(make(scenario), result), null)
})
