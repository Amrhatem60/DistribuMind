import assert from 'node:assert/strict'
import { beforeEach, test } from 'node:test'
import { apiRequest } from '../src/services/api.js'

beforeEach(() => {
  const items = new Map()
  globalThis.sessionStorage = {
    getItem: key => items.get(key) ?? null,
    setItem: (key, value) => items.set(key, value),
    removeItem: key => items.delete(key),
  }
  globalThis.window = new EventTarget()
})

function session() {
  sessionStorage.setItem('distribumind_session', JSON.stringify({ accessToken: 'fixture', refreshToken: 'refresh-fixture' }))
}

test('adds the business API prefix and parses a no-content mutation', async context => {
  session()
  const fetch = context.mock.method(globalThis, 'fetch', async (url, options) => {
    assert.equal(url, 'http://localhost:8080/api/v1/products/record/status')
    assert.equal(options.headers.get('Authorization'), 'Bearer fixture')
    assert.equal(options.headers.get('Content-Type'), 'application/json')
    return new Response(null, { status: 204 })
  })
  assert.equal(await apiRequest('/products/record/status', { method: 'PATCH', body: '{}' }), null)
  assert.equal(fetch.mock.callCount(), 1)
})

test('concurrent expired requests share a refresh and retry with the new access token', async context => {
  session()
  const fetch = context.mock.method(globalThis, 'fetch', async (url, options) => {
    if (url.endsWith('/auth/refresh')) {
      return Response.json({ accessToken: 'reissued', refreshToken: 'rotated' })
    }
    return options.headers.get('Authorization') === 'Bearer reissued'
      ? Response.json({ ok: true })
      : Response.json({ message: 'Expired' }, { status: 401 })
  })

  assert.deepEqual(await Promise.all([apiRequest('/products'), apiRequest('/categories')]), [{ ok: true }, { ok: true }])
  assert.equal(fetch.mock.calls.filter(call => call.arguments[0].endsWith('/auth/refresh')).length, 1)
})

test('permission errors are returned without refreshing the session', async context => {
  session()
  const fetch = context.mock.method(globalThis, 'fetch', async () =>
    Response.json({ message: 'Forbidden' }, { status: 403 }))
  await assert.rejects(apiRequest('/invoices'), { message: 'Forbidden' })
  assert.equal(fetch.mock.callCount(), 1)
})
