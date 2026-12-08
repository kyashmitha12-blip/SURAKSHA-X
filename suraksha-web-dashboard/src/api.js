async function getJson(path, signal) {
  let response
  try {
    response = await fetch(path, {
      signal: signal || AbortSignal.timeout(8000),
      cache: 'no-store',
      redirect: 'manual',
      headers: { Accept: 'application/json' }
    })
  } catch (err) {
    throw new Error(`Request to ${path} failed: ${err.message}`)
  }
  if (response.type === 'opaqueredirect' || response.status === 0) {
    throw new Error(`Cloudflare Access redirected ${path} to the login page (session expired). Reload the page to sign in again`)
  }
  if (response.status === 204) return null
  if (!response.ok) {
    throw new Error(`Backend responded with HTTP ${response.status} for ${path}`)
  }
  try {
    return await response.json()
  } catch {
    throw new Error(`Backend returned non-JSON data for ${path}`)
  }
}

export const api = {
  snapshot: (signal) => getJson('/api/v1/safety/snapshot', signal),
  alerts: (limit = 25, signal) => getJson(`/api/v1/safety/alerts?limit=${limit}`, signal),
  history: (limit = 20, signal) => getJson(`/api/v1/sensors/history?limit=${limit}`, signal)
}
