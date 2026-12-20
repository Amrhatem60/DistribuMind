import test from 'node:test'
import assert from 'node:assert/strict'
import { managesDecisions, mayForecast, mayUseAssistant } from '../src/services/capabilities.js'

test('decision and forecast capabilities preserve actual stored roles', () => {
  assert.equal(managesDecisions(['SUPER_ADMIN']), true)
  assert.equal(managesDecisions(['WAREHOUSE']), false)
  assert.equal(mayForecast(['WAREHOUSE']), true)
  assert.equal(mayForecast(['PURCHASING']), true)
  assert.equal(mayForecast(['SALES_REP']), false)
})

test('assistant access is a union of eligible roles without changing actual roles', () => {
  for (const role of ['SUPER_ADMIN','ADMIN','MANAGER','WAREHOUSE','PURCHASING','FINANCE']) assert.ok(mayUseAssistant([role]))
  for (const role of ['SALES_REP','DELIVERY','DELIVERY_COORDINATOR']) assert.equal(mayUseAssistant([role]), false)
  assert.ok(mayUseAssistant(['WAREHOUSE','DELIVERY']))
})
