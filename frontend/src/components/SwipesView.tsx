import { Fragment, useEffect, useState } from 'react'
import { api, type Outcome, type Swipe } from '../api'
import { count, errorText, money, time } from '../format'
import { usePoll, writeQuery } from '../hooks'

export interface SwipeFilter {
  outcome: Outcome | ''
  reason: string
  cardId: number | null
  last4: string
}

const PAGE = 100

/** Every processed event, newest first, with filters; live (2 s) by default. */
export default function SwipesView({ initial, onFilter }: { initial: SwipeFilter; onFilter: (f: SwipeFilter) => void }) {
  const [f, setF] = useState<SwipeFilter>(initial)
  const [last4, setLast4] = useState(initial.last4)
  const [live, setLive] = useState(true)
  const [older, setOlder] = useState<Swipe[]>([])
  const [olderDone, setOlderDone] = useState(false)
  const [loadingOlder, setLoadingOlder] = useState(false)
  const [open, setOpen] = useState<number | null>(null)
  const reasons = usePoll(api.reasons, [])
  const page = usePoll(() => api.swipes({ ...f, limit: PAGE }), [f.outcome, f.reason, f.cardId, f.last4], live ? 2000 : 0)

  useEffect(() => {
    writeQuery({ outcome: f.outcome, reason: f.reason, card: f.cardId == null ? '' : String(f.cardId) })
    onFilter(f)
    setOlder([])
    setOlderDone(false)
  }, [f, onFilter])

  const set = (patch: Partial<SwipeFilter>) => setF((x) => ({ ...x, ...patch }))
  const rows = [...(page.data ?? []), ...older]
  const loadOlder = async () => {
    const last = rows[rows.length - 1]
    if (!last) return
    setLoadingOlder(true)
    try {
      const more = await api.swipes({ ...f, before: last.id, limit: PAGE })
      setOlder((o) => [...o, ...more])
      if (more.length < PAGE) setOlderDone(true)
    } catch (e) {
      alert(errorText(e))
    } finally {
      setLoadingOlder(false)
    }
  }

  const filtered = f.outcome || f.reason || f.cardId != null || f.last4

  return (
    <div className="main">
      <div className="card list">
        <div className="filters">
          <div className="segmented" role="radiogroup" aria-label="Outcome">
            {(['', 'APPROVED', 'REJECTED'] as const).map((o) => (
              <button key={o} role="radio" aria-checked={f.outcome === o} className={f.outcome === o ? 'active' : ''} onClick={() => set({ outcome: o, reason: o === 'APPROVED' ? '' : f.reason })}>
                {o === '' ? 'All' : o === 'APPROVED' ? 'Approved' : 'Rejected'}
              </button>
            ))}
          </div>
          <select value={f.reason} onChange={(e) => set({ reason: e.target.value, outcome: e.target.value ? 'REJECTED' : f.outcome })} aria-label="Reason">
            <option value="">Any reason</option>
            {reasons.data?.map((r) => (
              <option key={r.reason} value={r.reason}>
                {r.label}
              </option>
            ))}
          </select>
          <input
            className="last4"
            placeholder="last 4"
            inputMode="numeric"
            maxLength={4}
            value={last4}
            onChange={(e) => setLast4(e.target.value.replace(/\D/g, ''))}
            onKeyDown={(e) => e.key === 'Enter' && (last4.length === 4 || last4 === '') && set({ last4 })}
            onBlur={() => (last4.length === 4 || last4 === '') && last4 !== f.last4 && set({ last4 })}
            aria-label="Card last four digits"
            title="Card's last four digits (Enter)"
          />
          {f.cardId != null && (
            <span className="chip">
              card #{f.cardId}
              <button className="icon tiny" onClick={() => set({ cardId: null })} aria-label="Remove card filter">
                ✕
              </button>
            </span>
          )}
          {filtered && (
            <button
              className="icon"
              onClick={() => {
                setLast4('')
                setF({ outcome: '', reason: '', cardId: null, last4: '' })
              }}
            >
              Clear filters
            </button>
          )}
          <div className="spacer" />
          <label className="toggle">
            <input type="checkbox" checked={live} onChange={(e) => setLive(e.target.checked)} />
            {live && <span className="live-dot" />} Live
          </label>
          <button onClick={() => page.refresh()}>↻ Refresh</button>
        </div>
        {page.error && <div className="banner bad">{page.error}</div>}
        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Processed</th>
                <th>Card</th>
                <th>Merchant</th>
                <th className="num">Amount</th>
                <th>Outcome</th>
                <th>Reason</th>
                <th className="hide-narrow">Event id</th>
                <th className="num hide-narrow">Partition · offset</th>
              </tr>
            </thead>
            <tbody>
              {rows.map((x) => (
                <Fragment key={x.id}>
                  <tr className={`row ${open === x.id ? 'open' : ''}`} onClick={() => setOpen(open === x.id ? null : x.id)}>
                    <td className="when">{time(x.processedAt)}</td>
                    <td className="pan">{x.last4 ? `•••• ${x.last4}` : <span className="faint">—</span>}</td>
                    <td className="ellip">{x.merchant ?? <span className="faint">—</span>}</td>
                    <td className="num mono-num">{money(x.amount, x.currency)}</td>
                    <td>
                      <span className={`badge ${x.outcome === 'APPROVED' ? 'ok' : 'bad'}`}>{x.outcome === 'APPROVED' ? '✓ Approved' : '✕ Rejected'}</span>
                    </td>
                    <td className="ellip">{x.reasonLabel ?? <span className="faint">—</span>}</td>
                    <td className="ellip muted hide-narrow" style={{ maxWidth: 160 }}>
                      {x.eventId ?? '—'}
                    </td>
                    <td className="num mono-num muted hide-narrow">
                      {x.partition} · {x.offset}
                    </td>
                  </tr>
                  {open === x.id && (
                    <tr className="detail">
                      <td colSpan={8}>
                        <div className="kv wide">
                          <span className="k">Event id</span>
                          <span className="v">{x.eventId ?? '—'}</span>
                          <span className="k">Outcome</span>
                          <span className="v">
                            {x.outcome}
                            {x.reason && ` · ${x.reason}`}
                          </span>
                          {x.detail && (
                            <>
                              <span className="k">Detail</span>
                              <span className="v">{x.detail}</span>
                            </>
                          )}
                          <span className="k">Event time</span>
                          <span className="v">{time(x.eventTime)}</span>
                          <span className="k">Merchant</span>
                          <span className="v">
                            {x.merchant ?? '—'}
                            {x.merchantCategory && ` · MCC ${x.merchantCategory}`}
                            {x.terminalId && ` · terminal ${x.terminalId}`}
                          </span>
                          <span className="k">Card id</span>
                          <span className="v">{x.cardId ?? 'not a known card'}</span>
                          <span className="k">Kafka</span>
                          <span className="v">
                            partition {x.partition}, offset {x.offset}
                          </span>
                        </div>
                      </td>
                    </tr>
                  )}
                </Fragment>
              ))}
              {page.data && rows.length === 0 && (
                <tr>
                  <td colSpan={8} className="empty">
                    No swipes{filtered ? ' match these filters' : ' yet'}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
          {page.data && page.data.length === PAGE && !olderDone && (
            <div className="more">
              <button onClick={loadOlder} disabled={loadingOlder}>
                {loadingOlder ? 'Loading…' : `Load ${PAGE} older`}
              </button>
            </div>
          )}
        </div>
        <div className="status-line">
          Showing {count(rows.length)} swipe{rows.length === 1 ? '' : 's'}, newest first
        </div>
      </div>
    </div>
  )
}
