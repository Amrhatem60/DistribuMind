import { clearSession, getCurrentUser, getRefreshToken, getToken, refreshSession } from './auth.js'

const API_ORIGIN = (import.meta.env?.VITE_API_BASE_URL || 'http://localhost:8080')
  .replace(/\/+$/, '')
  .replace(/\/api(?:\/v1)?$/, '')
let refreshInFlight

function resolveUrl(path) {
  const value = path.startsWith('/') ? path : `/${path}`
  if (value === '/auth' || value.startsWith('/auth/')) return `${API_ORIGIN}${value}`
  if (value === '/api/v1' || value.startsWith('/api/v1/')) return `${API_ORIGIN}${value}`
  return `${API_ORIGIN}/api/v1${value}`
}

async function parseResponse(response) {
  if (response.status === 204) return null
  const text = await response.text()
  if (!text) return null
  const contentType = response.headers.get('content-type') || ''
  if (contentType.includes('application/json')) {
    try { return JSON.parse(text) } catch { throw new Error('The server returned invalid JSON.') }
  }
  return text
}

function errorMessage(body, status) {
  if (typeof body === 'string' && body.trim()) return body
  const message = body?.message || body?.error
  if (typeof message === 'string') return message
  if (body?.errors && typeof body.errors === 'object') return Object.values(body.errors).join(' ')
  return `Request failed (${status})`
}

export async function apiRequest(path, options = {}) {
  const url = resolveUrl(path)
  const send = (token) => {
    const headers = new Headers(options.headers || {})
    if (options.body && !(options.body instanceof FormData) && !headers.has('Content-Type')) {
      headers.set('Content-Type', 'application/json')
    }
    if (token) headers.set('Authorization', `Bearer ${token}`)
    return fetch(url, { ...options, headers })
  }

  const originalToken = getToken()
  const originalRefresh = getRefreshToken()
  const originalUser = getCurrentUser()?.id
  let retriedToken
  let response = await send(originalToken)
  if (response.status === 401 && (!path.startsWith('/auth/') || path === '/auth/me')) {
    let token
    if (getRefreshToken() === originalRefresh) {
      refreshInFlight ||= refreshSession().finally(() => { refreshInFlight = undefined })
      token = await refreshInFlight
    } else if (originalUser && originalUser === getCurrentUser()?.id) {
      token = getToken()
    }
    if (token) {
      retriedToken = token
      response = await send(token)
    }
  }
  const body = await parseResponse(response)
  if (!response.ok) {
    if (response.status === 401 && (!path.startsWith('/auth/') || path === '/auth/me')) {
      const current = getToken()
      if (!current || current === (retriedToken || originalToken)) {
        clearSession()
        window.dispatchEvent(new Event('distribumind:session-expired'))
      }
    }
    throw new Error(errorMessage(body, response.status))
  }
  return body
}

export async function listAllPages(path) {
  const records = []
  for (let page = 0; ; page += 1) {
    const result = await apiRequest(`${path}?page=${page}&size=100`)
    records.push(...result.content)
    if (page + 1 >= result.totalPages) return records
  }
}

