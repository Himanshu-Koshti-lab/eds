import { useState } from 'react'
import { api, type Summary } from '../api'
import { ago, count, errorText, moneyShort, percent, time } from '../format'
import { readQuery, usePoll, writeQuery } from '../hooks'
import type { SwipeFilter } from './SwipesView'
import TimelineChart, { TimelineTable } from './TimelineChart'
import { Confirm, Stat, type Notify } from './ui'

const RANGES: [number, string][] = [
  [15, '15m'],
  [60, '1h'],
  [360, '6h'],
  [1440, '24h'],
  [0, 'All'],
]

function initialRange() {
  const r = readQuery('range')
  return RANGES.find(([m]) => String(m) === r)?.[0] ?? 60
}

export default function DashboardView({ lag, openSwipes, notify, admin }: { lag: number | null; openSwipes: (f: Partial<SwipeFilter>) => void; notify: Notify; admin: boolean }) {
  const [range, setRange] = useState(initialRange)
  const [asTable, setAsTable] = useState(false)
  const [clearing, setClearing] = useState(false)
  const summary = usePoll(() => api.summary(range), [range], 2000)
  const timeline = usePoll(() => api.timeline(range), [range], 2000)
  const recent = usePoll(() => api.swipes({ outcome: 'REJECTED', limit: 8 }), [], 2000)
  const s = summary.data

  const pick = (m: number) => {
    setRange(m)
    writeQuery({ range: m === 60 ? '' : String(m) })
  }

  return (
    <div className="scroll">
      <div className="page">
        <div className="toolbar card" style={{ borderBottom: undefined }}>
          <span className="muted small">Window</span>
          <div className="segmented" role="radiogroup" aria-label="Time window">
            {RANGES.map(([m, l]) => (
              <button key={m} role="radio" aria-checked={range === m} className={range === m ? 'active' : ''} onClick={() => pick(m)}>
                {l}
              </button>
            ))}
          </div>
          <span className="small faint">{s?.lastAt ? `last swipe ${ago(s.lastAt)}` : 'no swipes yet'}</span>
          <div className="spacer" />
          <span className="live-dot" title="Refreshes every 2 seconds" />
          {admin && (
            <button className="icon" onClick={() => setClearing(true)} title="Delete every processed swipe from the database">
              Clear history
            </button>
          )}
        </div>

        {summary.error && <div className="banner bad">{summary.error}</div>}

        <section className="stats" style={{ padding: 0 }}>
          <Stat label="Swipes" value={s ? count(s.total) : '—'} sub={s ? `${count(s.lastMinute)} in the last minute` : ' '} tone="accent" />
          <Stat label="Approved" value={s ? count(s.approved) : '—'} sub={s ? approvedSub(s) : ' '} />
          <Stat label="Rejected" value={s ? count(s.rejected) : '—'} sub={s ? `${s.reasons.length} distinct reason${s.reasons.length === 1 ? '' : 's'}` : ' '} tone={s && s.rejected > 0 ? 'bad' : ''} />
          <Stat label="Rejection rate" value={s ? (s.total ? percent(s.rejectionRate) : '—') : '—'} sub="rejected / all swipes" />
          <Stat label="Active cards" value={s ? `${s.activeCards} / ${s.cards}` : '—'} sub="ACTIVE status" />
          <Stat label="Consumer lag" value={count(lag)} sub="events not yet processed" tone={lag && lag > 1000 ? 'bad' : ''} />
        </section>

        <div className="grid-2">
          <div className="card">
            <div className="card-head">
              <span className="card-title">Swipes over time</span>
              <span className="card-sub">{timeline.data ? `per ${timeline.data.bucketMinutes} min` : ''}</span>
              <div className="spacer" />
              <span className="legend">
                <span>
                  <i className="approved" />
                  Approved
                </span>
                <span>
                  <i className="rejected" />
                  Rejected
                </span>
              </span>
              <div className="segmented">
                <button className={!asTable ? 'active tiny' : 'tiny'} onClick={() => setAsTable(false)}>
                  Chart
                </button>
                <button className={asTable ? 'active tiny' : 'tiny'} onClick={() => setAsTable(true)}>
                  Table
                </button>
              </div>
            </div>
            <div className="card-body">{timeline.data ? asTable ? <TimelineTable data={timeline.data} /> : <TimelineChart data={timeline.data} /> : <div className="chart-empty">Loading…</div>}</div>
          </div>

          <div className="card">
            <div className="card-head">
              <span className="card-title">Rejections by reason</span>
              <span className="card-sub">click one to see those swipes</span>
            </div>
            <div className="card-body">
              {s && s.reasons.length === 0 && <div className="empty">No rejections in this window</div>}
              <div className="reasons">
                {s?.reasons.map((r) => (
                  <button key={r.reason} className="reason-row" title={r.description} onClick={() => openSwipes({ outcome: 'REJECTED', reason: r.reason })}>
                    <span className="lbl">{r.label}</span>
                    <span className="track">
                      <span className="fill" style={{ width: `${(r.count / s.reasons[0].count) * 100}%`, display: 'block' }} />
                    </span>
                    <span className="n">{count(r.count)}</span>
                    <span className="pct">{percent(r.count / s.rejected, 0)}</span>
                  </button>
                ))}
              </div>
            </div>
          </div>
        </div>

        <div className="card">
          <div className="card-head">
            <span className="card-title">Latest rejections</span>
            <div className="spacer" />
            <button className="tiny" onClick={() => openSwipes({ outcome: 'REJECTED' })}>
              All swipes →
            </button>
          </div>
          <table className="data-table">
            <thead>
              <tr>
                <th>Processed</th>
                <th>Card</th>
                <th>Merchant</th>
                <th>Reason</th>
                <th>Detail</th>
              </tr>
            </thead>
            <tbody>
              {recent.data?.map((x) => (
                <tr key={x.id}>
                  <td className="when">{time(x.processedAt)}</td>
                  <td className="pan">{x.last4 ? `•••• ${x.last4}` : '—'}</td>
                  <td className="ellip">{x.merchant ?? '—'}</td>
                  <td>
                    <span className="badge bad">{x.reasonLabel}</span>
                  </td>
                  <td className="ellip muted">{x.detail}</td>
                </tr>
              ))}
              {recent.data?.length === 0 && (
                <tr>
                  <td colSpan={5} className="empty">
                    Nothing rejected yet
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
      </div>

      {clearing && (
        <Confirm
          title="Clear swipe history?"
          action="Delete history"
          typeToConfirm="clear"
          onClose={() => setClearing(false)}
          onConfirm={async () => {
            try {
              await api.clearStats()
              await Promise.all([summary.refresh(), timeline.refresh(), recent.refresh()])
              notify('Swipe history deleted')
            } catch (e) {
              throw new Error(errorText(e))
            }
          }}
        >
          <p>Every processed swipe is deleted from the EDS database, so all counts start again from zero. Cards stay.</p>
          <p>Kafka is not touched: the events are still on the topic, but EDS will not read them again (its offsets are committed).</p>
        </Confirm>
      )}
    </div>
  )
}

function approvedSub(s: Summary) {
  const a = s.approvedAmount[0]
  if (!a) return 'no amount yet'
  return `${moneyShort(a.amount, a.currency)}${s.approvedAmount.length > 1 ? ` + ${s.approvedAmount.length - 1} currencies` : ''}`
}
