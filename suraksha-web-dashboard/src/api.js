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
    throw new ApiError(`Request to ${url} was redirected unexpectedly`, 0)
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

function getJson(path, signal) {
  return requestJson(path, {
    signal,
    headers: { Accept: 'application/json' }
  })
}

// Public dashboard: read-only endpoints only. Actions such as buzzer control
// require dashboard login and are intentionally not exposed here.
export const api = {
  snapshot: (signal) => getJson('/api/v1/safety/snapshot', signal),
  alerts: (limit = 25, signal) => getJson(`/api/v1/safety/alerts?limit=${limit}`, signal),
  history: (limit = 20, signal) => getJson(`/api/v1/sensors/history?limit=${limit}`, signal)
}
