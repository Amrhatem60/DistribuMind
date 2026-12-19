import assert from 'node:assert/strict'
import test from 'node:test'
import { demoScenario, emptyScenario, renameAllocationRow, solvePayload } from './scenarios.js'

test('transportation demo sends explicit costs, capacities and feasible baseline quantities', () => {
  const payload = solvePayload(demoScenario('TRANSPORTATION'))
  assert.deepEqual(payload.allocation.sources.map(row => row.capacity), [200, 400, 1000])
  assert.deepEqual(payload.allocation.routes.map(row => row.unitCost), [5, 7, 12])
  assert.deepEqual(payload.baseline, { Cairo: 0, Giza: 0, Alexandria: 500 })
  assert.equal(payload.allocation.integer, true)
})

test('empty numeric fields stay missing and switching model starts a clean scenario', () => {
  const warehouse = solvePayload(emptyScenario('WAREHOUSE'))
  assert.equal(warehouse.allocation.routes[0].unitCost, null)
  assert.equal(warehouse.allocation.sources[0].capacity, null)
  assert.equal(warehouse.baseline, null)
  const eoq = solvePayload(emptyScenario('EOQ'))
  assert.equal(eoq.eoq.annualDemand, null)
  assert.equal(eoq.eoq.baselineQuantity, null)
  assert.equal('allocation' in eoq, false)
})

test('renaming a source preserves eligible lanes and their baseline allocations', () => {
  const renamed = renameAllocationRow(demoScenario('TRANSPORTATION'), 'sources', 0, 'Cairo North')
  const payload = solvePayload(renamed)
  assert.equal(payload.allocation.sources[0].name, 'Cairo North')
  assert.equal(payload.allocation.routes[0].source, 'Cairo North')
  assert.equal(payload.baseline.Cairo, 0)
})
