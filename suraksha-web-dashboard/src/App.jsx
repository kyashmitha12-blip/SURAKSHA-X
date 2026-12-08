import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { api, ApiError, basicAuthHeader } from './api'
import './styles.css'

const REFRESH_MS = 3000
const TELEMETRY_STALE_MS = 15000
const FALL_CATEGORIES = new Set(['CONFIRMED_FALL', 'POTENTIAL_FALL', 'UNUSUAL_INACTIVITY'])

function fmtNumber(value, digits = 1) {
  return typeof value === 'number' && Number.isFinite(value) ? value.toFixed(digits) : '—'
}

function fmtDateTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : date.toLocaleString()
}

function fmtTime(value) {
  if (!value) return '—'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '—' : date.toLocaleTimeString()
}

function ageLabel(value, now) {
  if (!value || now == null) return null
  const timestamp = new Date(value).getTime()
  if (!Number.isFinite(timestamp)) return null
  const seconds = Math.max(0, Math.floor((now - timestamp) / 1000))
  if (seconds < 60) return `${seconds}s ago`
  const minutes = Math.floor(seconds / 60)
  if (minutes < 60) return `${minutes} min ago`
  const hours = Math.floor(minutes / 60)
  if (hours < 24) return `${hours} h ago`
  return `${Math.floor(hours / 24)} d ago`
}

function riskTone(value) {
  switch (value) {
    case 'NORMAL':
    case 'SAFE':
      return 'good'
    case 'WARNING':
      return 'warn'
    case 'CRITICAL':
      return 'bad'
    default:
      return 'muted'
  }
}

function statusTone(value) {
  if (!value) return 'muted'
  if (value.startsWith('SAFE')) return 'good'
  if (value.startsWith('WARNING')) return 'warn'
  if (value.startsWith('CRITICAL')) return 'bad'
  return 'muted'
}

function Pill({ children, tone = 'muted' }) {
  return <span className={`pill ${tone}`}>{children}</span>
}

function MetricCard({ label, value, unit, hint }) {
  return (
    <article className="metric">
      <span className="metric-label">{label}</span>
      <p className="metric-value">
        {value}
        {value !== '—' && unit ? <span className="metric-unit">{unit}</span> : null}
      </p>
      <span className="metric-hint">{hint}</span>
    </article>
  )
}

function StatusRow({ label, active }) {
  return (
    <div className="status-row">
      <span>{label}</span>
      <span className={`dot ${active ? 'on' : 'off'}`} />
      <strong>{active ? 'UP' : 'DOWN'}</strong>
    </div>
  )
}

export default function App() {
  const [snapshot, setSnapshot] = useState(null)
  const [alerts, setAlerts] = useState([])
  const [history, setHistory] = useState([])
  const [alertFilter, setAlertFilter] = useState('falls')
  const [errors, setErrors] = useState({ snapshot: '', alerts: '', history: '' })
  const [loading, setLoading] = useState(true)
  const [lastUpdated, setLastUpdated] = useState(null)
  const [auth, setAuth] = useState(null)
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [authError, setAuthError] = useState('')
  const [signingIn, setSigningIn] = useState(false)
  const inFlight = useRef(false)

  const load = useCallback(async () => {
    if (!auth || inFlight.current) return
    inFlight.current = true
    try {
      const [snapshotResult, alertsResult, historyResult] = await Promise.allSettled([
        api.snapshot(auth),
        api.alerts(auth, 25),
        api.history(auth, 20)
      ])

      const unauthorized = [snapshotResult, alertsResult, historyResult].some(
        (result) => result.status === 'rejected' && result.reason?.status === 401
      )
      if (unauthorized) {
        setAuth(null)
        setAuthError('Your session ended. Sign in again.')
        setSnapshot(null)
        setAlerts([])
        setHistory([])
        setLastUpdated(null)
        setErrors({ snapshot: '', alerts: '', history: '' })
        return
      }

      const nextErrors = { snapshot: '', alerts: '', history: '' }

      if (snapshotResult.status === 'fulfilled') {
        setSnapshot(snapshotResult.value)
        setLastUpdated(new Date())
      } else {
        nextErrors.snapshot = snapshotResult.reason?.message || 'Unknown error'
      }

      if (alertsResult.status === 'fulfilled') {
        setAlerts(Array.isArray(alertsResult.value) ? alertsResult.value : [])
      } else {
        nextErrors.alerts = alertsResult.reason?.message || 'Unknown error'
      }

      if (historyResult.status === 'fulfilled') {
        setHistory(Array.isArray(historyResult.value) ? historyResult.value : [])
      } else {
        nextErrors.history = historyResult.reason?.message || 'Unknown error'
      }

      setErrors(nextErrors)
    } finally {
      inFlight.current = false
      setLoading(false)
    }
  }, [auth])

  useEffect(() => {
    if (!auth) return undefined
    load()
    const timer = setInterval(load, REFRESH_MS)
    return () => clearInterval(timer)
  }, [auth, load])

  const handleLogin = async (event) => {
    event.preventDefault()
    if (signingIn) return
    setSigningIn(true)
    setAuthError('')
    const header = basicAuthHeader(username.trim(), password)
    try {
      const initialSnapshot = await api.snapshot(header)
      setAuth(header)
      setSnapshot(initialSnapshot)
      setLastUpdated(new Date())
      setErrors({ snapshot: '', alerts: '', history: '' })
      setLoading(true)
      setPassword('')
    } catch (err) {
      if (err instanceof ApiError && err.status === 401) {
        setAuthError('Invalid username or password.')
      } else {
        setAuthError(err.message || 'Sign-in failed. Check the backend URL and try again.')
      }
    } finally {
      setSigningIn(false)
    }
  }

  const handleLogout = () => {
    setAuth(null)
    setAuthError('')
    setUsername('')
    setPassword('')
    setSnapshot(null)
    setAlerts([])
    setHistory([])
    setLastUpdated(null)
    setErrors({ snapshot: '', alerts: '', history: '' })
    setLoading(true)
  }

  const reading = snapshot?.latestReading || null
  const risk = snapshot?.latestRisk || null
  const device = snapshot?.device || null
  const health = snapshot?.systemHealth || null

  const fallAlerts = useMemo(
    () => alerts.filter((alert) => FALL_CATEGORIES.has(alert.alertCategory)),
    [alerts]
  )
  const visibleAlerts = alertFilter === 'falls' ? fallAlerts : alerts
  const recentReadings = useMemo(() => [...history].reverse(), [history])

  if (!auth) {
    return (
      <div className="app">
        <header className="topbar">
          <div className="brand">
            <h1>SURAKSHA-X</h1>
            <p>Wearable heat &amp; fall safety monitoring · protected dashboard</p>
          </div>
          <div className="topbar-right">
            <span className="muted">Backend sign-in required</span>
          </div>
        </header>

        <section className="panel login-panel">
          <div className="panel-head">
            <h2>Dashboard sign-in</h2>
            <span>Credentials are checked by the backend</span>
          </div>
          <p className="empty">
            Enter the dashboard username and password configured on the server. They are held only in this page
            and are never included in the static site build.
          </p>
          <form className="login-form" onSubmit={handleLogin}>
            <label>
              Username
              <input
                type="text"
                value={username}
                onChange={(event) => setUsername(event.target.value)}
                autoComplete="username"
                autoCapitalize="none"
                spellCheck="false"
                required
              />
            </label>
            <label>
              Password
              <input
                type="password"
                value={password}
                onChange={(event) => setPassword(event.target.value)}
                autoComplete="current-password"
                required
              />
            </label>
            {authError ? <div className="banner error">{authError}</div> : null}
            <button
              type="submit"
              className="refresh login-submit"
              disabled={signingIn || !username.trim() || !password}
            >
              {signingIn ? 'Signing in…' : 'Sign in'}
            </button>
          </form>
        </section>

        <footer>
          SURAKSHA-X dashboard · credentials are not stored in this site
        </footer>
      </div>
    )
  }

  const online = Boolean(lastUpdated) && !errors.snapshot

  const now = lastUpdated ? lastUpdated.getTime() : null
  const readingRecordedAt = reading?.recordedAt ? new Date(reading.recordedAt).getTime() : null
  const readingAgeMs = now != null && Number.isFinite(readingRecordedAt)
    ? Math.max(0, now - readingRecordedAt)
    : null
  const readingAge = readingAgeMs != null ? ageLabel(reading.recordedAt, now) : null
  const lastTelemetryAge = now != null && device?.lastCommunicationAt
    ? ageLabel(device.lastCommunicationAt, now)
    : null
  const hardwareSnapshot = Boolean(snapshot) && snapshot.dataSource !== 'SIMULATION' && !errors.snapshot
  const telemetryMissing = hardwareSnapshot && !reading
  const telemetryStale = hardwareSnapshot && Boolean(reading)
    && (health?.esp32Connected === false || (readingAgeMs != null && readingAgeMs > TELEMETRY_STALE_MS))

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <h1>SURAKSHA-X</h1>
          <p>Wearable heat &amp; fall safety monitoring · live backend data</p>
        </div>
        <div className="topbar-right">
          <span className={`live ${online ? 'on' : 'off'}`}>
            <span className="dot" /> {online ? 'API ONLINE' : 'API OFFLINE'}
          </span>
          <span className="muted">Updated {lastUpdated ? lastUpdated.toLocaleTimeString() : '—'}</span>
          <button type="button" className="refresh" onClick={load}>
            Refresh
          </button>
          <button type="button" className="refresh" onClick={handleLogout}>
            Sign out
          </button>
        </div>
      </header>

      {errors.snapshot ? (
        <div className="banner error">
          <strong>{errors.snapshot.includes('Cloudflare Access') ? 'Tunnel sign-in expired.' : 'Backend unavailable.'}</strong>{' '}
          {errors.snapshot}. Retrying every {REFRESH_MS / 1000} seconds.
        </div>
      ) : null}

      {snapshot?.modeBanner ? (
        <div className={`banner ${snapshot.dataSource === 'SIMULATION' ? 'sim' : 'info'}`}>
          {snapshot.modeBanner} · data source: {snapshot.dataSource} · mode: {snapshot.operatingMode}
        </div>
      ) : null}

      {telemetryMissing ? (
        <div className="banner stale">
          <strong>No telemetry stored yet.</strong> Connect the ESP32 over USB or Wi-Fi, or use simulation mode.
          The dashboard will update automatically.
        </div>
      ) : telemetryStale ? (
        <div className="banner stale">
          <strong>Telemetry is stale.</strong> Last reading {fmtDateTime(reading.recordedAt)}
          {readingAge ? ` (${readingAge})` : ''}. Showing the last stored values; check the ESP32, Wi-Fi, and
          backend.
        </div>
      ) : null}

      {loading && !snapshot ? (
        <p className="loading">Connecting to the SURAKSHA-X backend API…</p>
      ) : (
        <>
          <section className="metrics">
            <MetricCard
              label="Temperature"
              value={fmtNumber(reading?.temperature)}
              unit="°C"
              hint={reading ? `Recorded ${fmtTime(reading.recordedAt)}` : 'No reading stored yet'}
            />
            <MetricCard
              label="Humidity"
              value={fmtNumber(reading?.humidity)}
              unit="%"
              hint={reading ? (reading.readingValid ? 'Sensor reading valid' : reading.validationNote || 'Invalid reading') : 'No reading stored yet'}
            />
            <MetricCard
              label="Heat index"
              value={fmtNumber(reading?.heatIndex)}
              unit="°C"
              hint="Computed by backend from temperature + humidity"
            />
            <MetricCard
              label="Acceleration"
              value={fmtNumber(reading?.accelerationMagnitude, 2)}
              unit="g"
              hint={reading?.impactDetected ? 'Impact threshold exceeded' : 'Magnitude of X/Y/Z acceleration'}
            />
          </section>

          <section className={`panel risk-panel ${statusTone(risk?.overallStatus)}`}>
            <div className="panel-head">
              <h2>Risk status</h2>
              <span>{risk?.assessmentEngine ? `Engine: ${risk.assessmentEngine}` : 'Awaiting assessment'}</span>
            </div>
            <p className="big-status">{risk?.overallStatusLabel || 'No assessment yet'}</p>
            <div className="pill-row">
              <Pill tone={riskTone(risk?.overallRisk)}>Overall · {risk?.overallRisk || '—'}</Pill>
              <Pill tone={riskTone(risk?.environmentalRisk)}>Environment · {risk?.environmentalRisk || '—'}</Pill>
              <Pill tone={riskTone(risk?.movementRisk)}>Movement · {risk?.movementRisk || '—'}</Pill>
              <Pill>{risk?.movementState?.replaceAll('_', ' ') || 'NO MOVEMENT STATE'}</Pill>
            </div>
            <p className="action">{risk?.recommendedAction || 'Waiting for the first risk assessment from the backend.'}</p>
            <p className="fineprint">{risk?.heatMetricNote || ''}</p>
            <p className="fineprint">
              Assessed {fmtDateTime(risk?.assessedAt)}
              {risk?.potentialFallPendingConfirmation ? ' · Potential fall pending confirmation' : ''}
            </p>
          </section>

          <section className="panel health-panel">
            <div className="panel-head">
              <h2>System health</h2>
              <span>{device?.deviceId || 'no device'}</span>
            </div>
            <div className="status-list">
              <StatusRow label="Backend" active={health?.backendConnected} />
              <StatusRow label="MySQL database" active={health?.databaseConnected} />
              <StatusRow label="ESP32 device" active={health?.esp32Connected} />
            </div>
            <dl className="facts">
              <div><dt>Device link</dt><dd>{device?.connectionStatus || '—'}</dd></div>
              <div><dt>Firmware</dt><dd>{device?.firmwareVersion || '—'}</dd></div>
              <div>
                <dt>Last telemetry</dt>
                <dd>
                  {fmtDateTime(device?.lastCommunicationAt)}
                  {lastTelemetryAge ? ` (${lastTelemetryAge})` : ''}
                </dd>
              </div>
              <div><dt>Readings stored</dt><dd>{health?.totalReadings ?? '—'}</dd></div>
              <div><dt>Alerts stored</dt><dd>{health?.totalAlerts ?? '—'}</dd></div>
              <div><dt>Unacknowledged</dt><dd>{health?.unacknowledgedAlerts ?? '—'}</dd></div>
            </dl>
          </section>

          <section className="panel alerts-panel">
            <div className="panel-head">
              <h2>Fall &amp; safety alerts</h2>
              <div className="tabs">
                <button
                  type="button"
                  className={alertFilter === 'falls' ? 'active' : ''}
                  onClick={() => setAlertFilter('falls')}
                >
                  Falls ({fallAlerts.length})
                </button>
                <button
                  type="button"
                  className={alertFilter === 'all' ? 'active' : ''}
                  onClick={() => setAlertFilter('all')}
                >
                  All alerts ({alerts.length})
                </button>
              </div>
            </div>
            {errors.alerts ? (
              <div className="banner error">
                <strong>Alerts unavailable.</strong> {errors.alerts}.
                {alerts.length > 0 ? ' Showing the last successfully loaded alerts.' : ''}
              </div>
            ) : null}
            {visibleAlerts.length === 0 ? (
              errors.alerts ? null : (
                <p className="empty">
                  {alertFilter === 'falls'
                    ? 'No fall alerts have been recorded by the backend.'
                    : 'No alerts have been recorded by the backend.'}
                </p>
              )
            ) : (
              <ul className="alert-list">
                {visibleAlerts.map((alert) => (
                  <li key={alert.id} className={`alert ${FALL_CATEGORIES.has(alert.alertCategory) ? 'is-fall' : ''}`}>
                    <div className="alert-top">
                      <Pill tone={riskTone(alert.riskLevel)}>{alert.riskLevel}</Pill>
                      <strong>{alert.alertCategory?.replaceAll('_', ' ')}</strong>
                      <span className="muted">{fmtDateTime(alert.createdAt)}</span>
                    </div>
                    <p>{alert.eventDescription}</p>
                    <p className="alert-meta">
                      {alert.temperatureAtDetection != null ? `Temp ${fmtNumber(alert.temperatureAtDetection)} °C` : ''}
                      {alert.humidityAtDetection != null ? ` · Humidity ${fmtNumber(alert.humidityAtDetection)} %` : ''}
                      {alert.accelerationMagnitude != null ? ` · Accel ${fmtNumber(alert.accelerationMagnitude, 2)} g` : ''}
                      {` · ${alert.acknowledged ? 'Acknowledged' : 'Unacknowledged'}`}
                      {alert.incidentId ? ` · Incident ${alert.incidentId}` : ''}
                    </p>
                  </li>
                ))}
              </ul>
            )}
          </section>

          <section className="panel history-panel">
            <div className="panel-head">
              <h2>Recent sensor readings</h2>
              <span>{recentReadings.length ? `${recentReadings.length} stored samples` : 'waiting for telemetry'}</span>
            </div>
            {errors.history ? (
              <div className="banner error">
                <strong>Readings unavailable.</strong> {errors.history}.
                {history.length > 0 ? ' Showing the last successfully loaded readings.' : ''}
              </div>
            ) : null}
            {recentReadings.length === 0 ? (
              errors.history ? null : (
                <p className="empty">
                  No readings stored yet. This dashboard only displays data persisted by the backend. Connect the
                  ESP32 over USB/Wi-Fi, or use the existing simulation mode for clearly labelled test data.
                </p>
              )
            ) : (
              <div className="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>Time</th>
                      <th>Temp °C</th>
                      <th>Humidity %</th>
                      <th>Heat index °C</th>
                      <th>Accel g</th>
                      <th>Impact</th>
                      <th>Valid</th>
                    </tr>
                  </thead>
                  <tbody>
                    {recentReadings.map((row) => (
                      <tr key={row.id}>
                        <td>{fmtTime(row.recordedAt)}</td>
                        <td>{fmtNumber(row.temperature)}</td>
                        <td>{fmtNumber(row.humidity)}</td>
                        <td>{fmtNumber(row.heatIndex)}</td>
                        <td>{fmtNumber(row.accelerationMagnitude, 2)}</td>
                        <td>{row.impactDetected ? 'YES' : 'no'}</td>
                        <td>{row.readingValid ? 'yes' : 'NO'}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </section>
        </>
      )}

      <footer>
        Data source: Spring Boot REST API · auto-refresh every {REFRESH_MS / 1000} s · this dashboard does not
        generate or replay simulated readings.
      </footer>
    </div>
  )
}
