// Empty for same-origin Docker/nginx and the Vite proxy. GitHub Pages builds
// set this to the Railway HTTPS origin, for example https://name.up.railway.app.
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/+$/, '')

export class ApiError extends Error {
  constructor(message, status) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

function apiUrl(path) {
  return `${API_BASE_URL}${path}`
}

export function basicAuthHeader(username, password) {
  const bytes = new TextEncoder().encode(`${username}:${password}`)
  let binary = ''
  bytes.forEach((byte) => {
    binary += String.fromCharCode(byte)
  })
  return `Basic ${btoa(binary)}`
}

function headersFor(auth, extra = {}) {
  return auth ? { ...extra, Authorization: auth } : extra
}

async function requestJson(path, options) {
  const url = apiUrl(path)
  let response
  try {
    response = await fetch(url, {
      ...options,
      signal: options.signal || AbortSignal.timeout(8000),
      cache: 'no-store',
      credentials: 'omit',
      redirect: 'manual'
    })
  } catch (err) {
    throw new ApiError(`Request to ${url} failed: ${err.message}`, 0)
  }
  if (response.type === 'opaqueredirect' || response.status === 0) {
    throw new ApiError(`Request to ${url} was redirected (session expired). Reload the page and sign in again`, 0)
  }
  if (response.status === 204) return null
  if (!response.ok) {
    throw new ApiError(`Backend responded with HTTP ${response.status} for ${url}`, response.status)
  }
  try {
    return await response.json()
  } catch {
    throw new ApiError(`Backend returned non-JSON data for ${url}`, response.status)
  }
}

function getJson(path, auth, signal) {
  return requestJson(path, {
    signal,
    headers: headersFor(auth, { Accept: 'application/json' })
  })
}

function postJson(path, auth, body, signal) {
  return requestJson(path, {
    method: 'POST',
    signal,
    headers: headersFor(auth, { Accept: 'application/json', 'Content-Type': 'application/json' }),
    body: JSON.stringify(body)
  })
}

export const api = {
  snapshot: (auth, signal) => getJson('/api/v1/safety/snapshot', auth, signal),
  alerts: (auth, limit = 25, signal) => getJson(`/api/v1/safety/alerts?limit=${limit}`, auth, signal),
  history: (auth, limit = 20, signal) => getJson(`/api/v1/sensors/history?limit=${limit}`, auth, signal),
  sendBuzzer: (auth, action, deviceId) => postJson('/api/v1/device/buzzer', auth, { action, deviceId })
}
