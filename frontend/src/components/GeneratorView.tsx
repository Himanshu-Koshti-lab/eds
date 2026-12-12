import { useEffect, useState } from 'react'
import { api } from '../api'
import { ago, count, errorText } from '../format'
import { usePoll } from '../hooks'
import { JsonView, type Notify } from './ui'

const SCENARIOS: [string, string, string][] = [
  ['VALID', 'Valid swipe', 'an active card, within its limit'],
  ['MALFORMED_EVENT', 'Malformed event', 'broken JSON or a missing field'],
  ['DUPLICATE_EVENT', 'Duplicate event', 'repeats a recent eventId'],
  ['INVALID_CARD_NUMBER', 'Invalid card number', 'wrong Luhn check digit'],
  ['UNKNOWN_CARD', 'Unknown card', 'a valid number EDS does not know'],
  ['CARD_INACTIVE', 'Inactive card', 'the INACTIVE test card'],
  ['CARD_BLOCKED', 'Blocked card', 'the BLOCKED test card'],
  ['CARD_LOST_STOLEN', 'Lost / stolen card', 'the LOST_STOLEN test card'],
  ['CARD_CLOSED', 'Closed card', 'the CLOSED test card'],
  ['CARD_EXPIRED', 'Expired card', 'a card past its expiry month'],
  ['EXPIRY_MISMATCH', 'Expiry mismatch', 'wrong MM/YY on the event'],
  ['INVALID_AMOUNT', 'Invalid amount', 'zero or negative'],
  ['LIMIT_EXCEEDED', 'Over the limit', 'above the per-swipe limit'],
]

const EXAMPLE = `{
  "eventId": "7f0c2a6e-3c1b-4a55-9d1e-2b8f0f6a9c11",
  "cardNumber": "4111111111111111",
  "expiry": "08/29",
  "amount": 1250.00,
  "currency": "INR",
  "merchant": "Corner Grocery",
  "merchantCategory": "5411",
  "terminalId": "T-1001",
  "timestamp": "2026-12-12T10:15:00Z"
}`

/** Writes test events to the topic: a steady stream, or one of a kind. */
export default function GeneratorView({ notify, admin }: { notify: Notify; admin: boolean }) {
  const gen = usePoll(api.generator, [], 1000)
  const g = gen.data
  const [rate, setRate] = useState(20)
  const [invalid, setInvalid] = useState(20)
  const [n, setN] = useState(1)
  const [busy, setBusy] = useState(false)

  // Show the running generator's settings, not the form's defaults.
  useEffect(() => {
    if (g?.running && g.rate != null && g.invalidPercent != null) {
      setRate(g.rate)
      setInvalid(g.invalidPercent)
    }
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [g?.running])

  const act = async (f: () => Promise<unknown>, done: string) => {
    setBusy(true)
    try {
      await f()
      await gen.refresh()
      notify(done)
    } catch (e) {
      notify(errorText(e), 'bad')
    } finally {
      setBusy(false)
    }
  }

  if (g && !g.enabled) {
    return (
      <div className="page">
        <div className="banner warn" style={{ margin: 0 }}>
          The test generator is off on this server. Start EDS with <code>EDS_DEV_GENERATOR=true</code> (<code>make backend</code> and docker compose do) to use it, or produce events to the topic
          another way (Hawkeye's Produce screen, kcat, kafka-console-producer). The event format is below.
        </div>
        <div className="card">
          <div className="card-head">
            <span className="card-title">Event format</span>
          </div>
          <div className="card-body">
            <JsonView json={EXAMPLE} />
          </div>
        </div>
      </div>
    )
  }

  return (
    <div className="scroll">
      <div className="page">
        {!admin && (
          <div className="banner info" style={{ margin: 0 }}>
            Read-only: you can watch the generator, but only an admin can start, stop or send events.
          </div>
        )}
        <div className="gen-grid">
          <div className="card">
            <div className="card-head">
              <span className="card-title">Stream</span>
              <div className="spacer" />
              {g?.running ? (
                <span className="badge ok">
                  <span className="live-dot" /> running
                </span>
              ) : (
                <span className="badge idle">stopped</span>
              )}
            </div>
            <div className="form">
              <label className="field">
                <span className="field-label">
                  Events per second <span className="spacer" /> <span className="hint">max {g?.maxRate ?? '…'}</span>
                </span>
                <input type="number" min={1} max={g?.maxRate} value={rate} onChange={(e) => setRate(Number(e.target.value))} />
                <div className="presets">
                  {[1, 5, 20, 100, 250].map((r) => (
                    <button key={r} className={`tiny ${rate === r ? 'active' : ''}`} onClick={() => setRate(r)}>
                      {r}/s
                    </button>
                  ))}
                </div>
              </label>
              <label className="field">
                <span className="field-label">
                  Built to be rejected <span className="spacer" /> <b className="strong" style={{ color: 'var(--heading)' }}>{invalid}%</b>
                </span>
                <input type="range" min={0} max={100} value={invalid} onChange={(e) => setInvalid(Number(e.target.value))} />
                <span className="hint">A random kind of invalid event each time. The rest are valid, but EDS still rejects them if you block their card.</span>
              </label>
              <div className="form-actions">
                <button className="primary" disabled={!admin || busy || !(rate >= 1)} onClick={() => act(() => api.startGenerator(rate, invalid), g?.running ? 'Generator restarted' : 'Generator started')}>
                  {g?.running ? '↻ Restart' : '▶ Start'}
                </button>
                <button className="danger" disabled={!admin || busy || !g?.running} onClick={() => act(api.stopGenerator, 'Generator stopped')}>
                  ■ Stop
                </button>
              </div>
              <div className="kv">
                <span className="k">Sent</span>
                <span className="v">{count(g?.sent)}</span>
                <span className="k">Failed</span>
                <span className={`v ${g?.failed ? 'bad-text' : ''}`}>{count(g?.failed)}</span>
                <span className="k">Started</span>
                <span className="v">{g?.startedAt ? ago(g.startedAt) : '—'}</span>
                {g?.lastError && (
                  <>
                    <span className="k">Last error</span>
                    <span className="v bad-text">{g.lastError}</span>
                  </>
                )}
              </div>
            </div>
          </div>

          <div className="card">
            <div className="card-head">
              <span className="card-title">Send one kind</span>
              <span className="card-sub">each button writes events of that kind to the topic now</span>
              <div className="spacer" />
              <label className="toolbar" style={{ border: 'none', padding: 0 }}>
                <span className="muted small">count</span>
                <input type="number" min={1} max={1000} value={n} onChange={(e) => setN(Number(e.target.value))} style={{ width: 70 }} />
              </label>
            </div>
            <div className="card-body">
              <div className="scenarios">
                {SCENARIOS.map(([id, label, sub]) => (
                  <button key={id} className={id === 'VALID' ? 'valid' : ''} disabled={!admin || busy || !(n >= 1)} onClick={() => act(() => api.send(id, n), `Sent ${n} × ${label}`)}>
                    <span>{label}</span>
                    <span className="s">{sub}</span>
                  </button>
                ))}
              </div>
            </div>
          </div>
        </div>

        <div className="card">
          <div className="card-head">
            <span className="card-title">Event format</span>
            <span className="card-sub">what EDS expects on the topic: JSON, one event per record. expiry, merchantCategory, terminalId and timestamp are optional.</span>
          </div>
          <div className="card-body">
            <JsonView json={EXAMPLE} />
          </div>
        </div>
      </div>
    </div>
  )
}
