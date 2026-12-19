import test from 'node:test'
import assert from 'node:assert/strict'
import { coverageMonths, forecastChart, forecastInput, previousDays } from './forecastPresentation.js'

const form = {
  productId: 'product', warehouseId: '', from: '2026-07-01', to: '2026-12-13',
  horizon: '7', frequency: 'DAILY', leadTimeDays: '', serviceLevel: '', orderingCost: '', holdingCost: '',
}

test('normalizes optional scope and numeric assumptions', () => {
  assert.deepEqual(forecastInput({ ...form, leadTimeDays: '5', serviceLevel: '95' }), {
    ...form, warehouseId: null, horizon: 7, leadTimeDays: 5, serviceLevel: 95, orderingCost: null, holdingCost: null,
  })
})

test('keeps unknown observations distinct from recorded zeros', () => {
  const history = [{ date: '2026-12-12', quantity: null }, { date: '2026-12-13', quantity: 0 }]
  assert.deepEqual(forecastChart(history, [{ date: '2026-12-14', quantity: 1 }]), [
    { date: '2026-12-12', actual: null }, { date: '2026-12-13', actual: 0 }, { date: '2026-12-14', predicted: 1 },
  ])
})

test('coverage keeps zero issues, missing days and depletion evidence separate', () => {
  assert.deepEqual(coverageMonths([
    { date: '2026-11-30', observed: false, depletionUnverified: true },
    { date: '2026-12-01', observed: true, zeroIssues: true, depleted: true },
    { date: '2026-12-02', observed: true, zeroIssues: false, depletionUnverified: true },
  ]), [
    { date: '2026-11', issues: 0, zero: 0, missing: 1, depleted: 0, unverified: 1 },
    { date: '2026-12', issues: 1, zero: 1, missing: 0, depleted: 1, unverified: 1 },
  ])
})

test('validates scope, history and paired advice assumptions', () => {
  assert.throws(() => forecastInput({ ...form, productId: '' }), /product/)
  assert.throws(() => forecastInput({ ...form, from: '2024-01-01' }), /730/)
  assert.throws(() => forecastInput({ ...form, from: '2026-12-14' }), /ordered/)
  assert.throws(() => forecastInput({ ...form, orderingCost: '50' }), /EOQ/)
  assert.throws(() => forecastInput({ ...form, serviceLevel: '95' }), /lead time/)
  assert.equal(previousDays('2024-03-01', 1), '2024-02-29')
})

