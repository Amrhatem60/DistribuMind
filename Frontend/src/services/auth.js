const API_ORIGIN = (import.meta.env?.VITE_API_BASE_URL || 'http://localhost:8080')
  .replace(/\/+$/, '')
  .replace(/\/api(?:\/v1)?$/, '')
const SESSION_KEY = 'distribumind_session'

function readSession() {
  try {
    const raw = sessionStorage.getItem(SESSION_KEY)
    return raw ? JSON.parse(raw) : null
  } catch {
    sessionStorage.removeItem(SESSION_KEY)
    return null
  }
}

function saveSession(session) {
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(session))
}

export function getToken() {
  return readSession()?.accessToken || null
}

export function getRefreshToken() {
  return readSession()?.refreshToken || null
}

export function getCurrentUser() {
  return readSession()?.user || null
}

export function updateCurrentUser(user) {
  const session = readSession()
  if (session && user) saveSession({ ...session, user })
}

export function isLoggedIn() {
  const session = readSession()
  return Boolean(session?.accessToken && session?.refreshToken)
}

async function readResponse(response) {
  const text = await response.text()
  let body = null
  if (text) {
    try { body = JSON.parse(text) } catch { body = text }
  }
  if (!response.ok) {
    const message = typeof body === 'string' ? body : body?.message || body?.error || body?.errors
    const fields = body?.errors && typeof body.errors === 'object' ? body.errors : null
    const error = new Error(typeof message === 'string' ? message : fields ? 'Review the fields below.' : `Request failed (${response.status})`)
    if (fields) error.fields = fields
    throw error
  }
  return body
}

async function startSession(action, credentials) {
  const response = await fetch(`${API_ORIGIN}/auth/${action}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(credentials),
  })
  const session = await readResponse(response)
  if (!session?.accessToken || !session?.refreshToken || !session?.user) {
    throw new Error('The server returned an incomplete sign-in response.')
  }
  saveSession(session)
  return session.user
}

export const login = (email, password) => startSession('login', { email, password })
export const signInWithOtp = (challengeId, code) => startSession('otp/login', { challengeId, code })

export async function mockOtpMode(signal) {
  return readResponse(await fetch(`${API_ORIGIN}/auth/otp/mode`, { signal }))
}

async function otpRequest(action, body) {
  return readResponse(await fetch(`${API_ORIGIN}/auth/otp/${action}`, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: JSON.stringify(body),
  }))
}

export const requestMockOtp = (identifier, purpose) => otpRequest('request', { identifier, purpose })
export const verifyMockRegistration = (challengeId, code) => otpRequest('verify-registration', { challengeId, code })
export const finishMockRegistration = (ticket, fullName) => otpRequest('register', { ticket, fullName })

export async function refreshSession() {
  const refreshToken = getRefreshToken()
  if (!refreshToken) return null
  try {
    const response = await fetch(`${API_ORIGIN}/auth/refresh`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    })
    const session = await readResponse(response)
    if (!session?.accessToken || !session?.refreshToken) throw new Error('Invalid refresh response')
    if (getRefreshToken() !== refreshToken) return null
    saveSession({ ...session, user: session.user || getCurrentUser() })
    return session.accessToken
  } catch {
    if (getRefreshToken() === refreshToken) clearSession()
    return null
  }
}

export async function logout() {
  const accessToken = getToken()
  const refreshToken = getRefreshToken()
  try {
    if (accessToken && refreshToken) {
      try {
        await fetch(`${API_ORIGIN}/auth/logout`, {
          method: 'POST',
          headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${accessToken}` },
          body: JSON.stringify({ refreshToken }),
        })
      } catch {}
    }
  } finally {
    clearSession()
  }
}

export function clearSession() {
  sessionStorage.removeItem(SESSION_KEY)
}


