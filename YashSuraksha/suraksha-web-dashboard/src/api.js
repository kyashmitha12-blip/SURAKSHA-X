const BASE_URL = import.meta.env.VITE_API_BASE_URL || ''

async function getJson(path, signal) {
  const response = await fetch(`${BASE_URL}${path}`, {
    signal,
    headers: { Accept: 'application/json' }
  })
  if (response.status === 204) return null
  if (!response.ok) {
    throw new Error(`Backend responded with HTTP ${response.status} for ${path}`)
  }
  return response.json()
}

export const api = {
  snapshot: (signal) => getJson('/api/v1/safety/snapshot', signal),
  alerts: (limit = 25, signal) => getJson(`/api/v1/safety/alerts?limit=${limit}`, signal),
  history: (limit = 20, signal) => getJson(`/api/v1/sensors/history?limit=${limit}`, signal)
}
