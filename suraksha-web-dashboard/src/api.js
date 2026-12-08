// Empty for same-origin Docker/nginx and the Vite proxy. GitHub Pages builds
// set this to the Railway HTTPS origin, for example https://name.up.railway.app.
const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/+$/, '')

function apiUrl(path) {
  return `${API_BASE_URL}${path}`
}

async function getJson(path, signal) {
  const url = apiUrl(path)
  let response
  try {
    response = await fetch(url, {
      signal: signal || AbortSignal.timeout(8000),
      cache: 'no-store',
      redirect: 'manual',
      headers: { Accept: 'application/json' }
    })
  } catch (err) {
    throw new Error(`Request to ${url} failed: ${err.message}`)
  }
  if (response.type === 'opaqueredirect' || response.status === 0) {
    throw new Error(`Cloudflare Access redirected ${url} to the login page (session expired). Reload the page to sign in again`)
  }
  if (response.status === 204) return null
  if (!response.ok) {
    throw new Error(`Backend responded with HTTP ${response.status} for ${url}`)
  }
  try {
    return await response.json()
  } catch {
    throw new Error(`Backend returned non-JSON data for ${url}`)
  }
}

export const api = {
  snapshot: (signal) => getJson('/api/v1/safety/snapshot', signal),
  alerts: (limit = 25, signal) => getJson(`/api/v1/safety/alerts?limit=${limit}`, signal),
  history: (limit = 20, signal) => getJson(`/api/v1/sensors/history?limit=${limit}`, signal)
}
