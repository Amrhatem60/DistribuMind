import assert from 'node:assert/strict'
import test from 'node:test'
import { fillReportingDates, observeDashboardRequest } from '../src/features/dashboard/dashboardRequests.js'

test('a canceled report cannot overwrite the current period when requests finish out of order', async () => {
  const changes = []
  let resolveOld
  const cancelOld = observeDashboardRequest(() => new Promise(resolve => { resolveOld = resolve }), state => changes.push(state))
  cancelOld()
  observeDashboardRequest(async () => ({ period: 'new' }), state => changes.push(state))
  await Promise.resolve()
  resolveOld({ period: 'old' })
  await Promise.resolve()
  assert.deepEqual(changes, [{ status: 'loading' }, { status: 'loading' }, { status: 'ready', data: { period: 'new' } }])
})

test('failure has no retained value and a later empty or successful report can recover independently', async () => {
  const changes = []
  const publish = state => changes.push(state)
  observeDashboardRequest(async () => { throw new Error('Unavailable') }, publish)
  await Promise.resolve()
  assert.deepEqual(changes.at(-1), { status: 'failed', error: 'Unavailable' })
  observeDashboardRequest(async () => null, publish)
  await Promise.resolve()
  assert.deepEqual(changes.at(-1), { status: 'empty', data: null })
  observeDashboardRequest(async () => ({ revenue: 25 }), publish)
  await Promise.resolve()
  assert.deepEqual(changes.at(-1), { status: 'ready', data: { revenue: 25 } })
})

test('bounded calendar charts fill inactive dates without fabricating a series for an empty period', () => {
  assert.deepEqual(fillReportingDates([],['value'],'2026-01-01','2026-01-03'),[])
  assert.deepEqual(fillReportingDates([{date:'2026-01-02',value:5}],['value'],'2026-01-01','2026-01-03'),[
    {date:'2026-01-01',value:0},{date:'2026-01-02',value:5},{date:'2026-01-03',value:0},
  ])
})

test('missing contribution on an observed invoice date stays unavailable', () => {
  assert.deepEqual(fillReportingDates([{date:'2026-01-02',net:100,contribution:null}],
    ['net','contribution'],'2026-01-01','2026-01-03'), [
    {date:'2026-01-01',net:0,contribution:0},
    {date:'2026-01-02',net:100,contribution:null},
    {date:'2026-01-03',net:0,contribution:0},
  ])
})
