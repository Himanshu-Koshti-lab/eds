import { useEffect, useRef, useState } from 'react'
import type { Timeline } from '../api'
import { clock, count, percent } from '../format'

const H = 300
const M = { top: 10, right: 6, bottom: 22, left: 44 }

/** 1, 2, 5 × 10^n at or above x: round axis maxima. */
function niceCeil(x: number) {
  if (x <= 0) return 4
  const p = 10 ** Math.floor(Math.log10(x))
  for (const m of [1, 2, 2.5, 5, 10]) if (m * p >= x) return m * p
  return 10 * p
}

/** A bar segment with only its top corners rounded (the data end); the base stays square on the axis. */
function topRounded(x: number, y: number, w: number, h: number, r: number) {
  r = Math.max(0, Math.min(r, w / 2, h))
  return `M${x},${y + h}V${y + r}Q${x},${y} ${x + r},${y}H${x + w - r}Q${x + w},${y} ${x + w},${y + r}V${y + h}Z`
}

function label(iso: string, bucketMinutes: number) {
  if (bucketMinutes < 1440) return clock(iso)
  const d = new Date(iso)
  return `${d.getDate()}/${d.getMonth() + 1}`
}

/**
 * Swipes per time bucket, approved stacked under rejected. Hover a column for its numbers; "Table" shows the same
 * data as rows.
 */
export default function TimelineChart({ data }: { data: Timeline }) {
  const ref = useRef<HTMLDivElement>(null)
  const [width, setWidth] = useState(800)
  const [hover, setHover] = useState<number | null>(null)

  useEffect(() => {
    const el = ref.current
    if (!el) return
    const ro = new ResizeObserver(([e]) => setWidth(Math.max(300, e.contentRect.width)))
    ro.observe(el)
    return () => ro.disconnect()
  }, [])

  const b = data.buckets
  const total = b.reduce((s, x) => s + x.approved + x.rejected, 0)
  const max = niceCeil(Math.max(0, ...b.map((x) => x.approved + x.rejected)))
  const iw = width - M.left - M.right
  const ih = H - M.top - M.bottom
  const band = iw / Math.max(1, b.length)
  const gap = Math.min(4, band * 0.25)
  const bw = Math.max(1, band - gap)
  const y = (v: number) => (v / max) * ih
  const ticks = [0, max / 2, max]
  const every = Math.max(1, Math.ceil(b.length / Math.max(2, Math.floor(iw / 70))))

  const h = hover === null ? null : b[hover]
  const tipLeft = hover === null ? 0 : Math.min(width - 190, Math.max(0, M.left + hover * band + band / 2 - 85))

  return (
    <div className="chart" ref={ref}>
      {total === 0 && <div className="chart-empty">No swipes in this window yet. Send events to the topic, e.g. with Hawkeye's Generate Events.</div>}
      {total > 0 && (
        <svg
          width={width}
          height={H}
          viewBox={`0 0 ${width} ${H}`}
          role="img"
          aria-label={`Swipes per ${data.bucketMinutes} minute${data.bucketMinutes > 1 ? 's' : ''}: ${count(total)} in total`}
          onMouseLeave={() => setHover(null)}
        >
          <g transform={`translate(${M.left},${M.top})`}>
            {ticks.map((t) => (
              <g key={t}>
                <line x1={0} x2={iw} y1={ih - y(t)} y2={ih - y(t)} className={t === 0 ? 'base' : 'grid'} />
                <text x={-8} y={ih - y(t) + 3.5} textAnchor="end" className="tick">
                  {count(t)}
                </text>
              </g>
            ))}
            {b.map((x, i) => {
              const left = i * band + gap / 2
              const ha = y(x.approved)
              const hr = y(x.rejected)
              // 2px of surface between the two segments, when both are there.
              const sep = ha > 0 && hr > 0 ? 2 : 0
              return (
                <g key={x.start}>
                  <rect className={`col-hit ${hover === i ? 'on' : ''}`} x={i * band} y={0} width={band} height={ih} onMouseEnter={() => setHover(i)} />
                  {ha > 0 && (
                    <path className="b-approved" d={hr > 0 ? `M${left},${ih}V${ih - ha}H${left + bw}V${ih}Z` : topRounded(left, ih - ha, bw, ha, 3)} pointerEvents="none" />
                  )}
                  {hr > 0 && <path className="b-rejected" d={topRounded(left, ih - ha - sep - hr, bw, hr, 3)} pointerEvents="none" />}
                  {i % every === 0 && (
                    <text x={i * band + band / 2} y={ih + 15} textAnchor="middle" className="tick">
                      {label(x.start, data.bucketMinutes)}
                    </text>
                  )}
                </g>
              )
            })}
          </g>
        </svg>
      )}
      {h && (
        <div className="chart-tip" style={{ left: tipLeft, top: 4 }}>
          <span className="t">
            {new Date(h.start).toLocaleString([], { hour12: false })} · {data.bucketMinutes} min
          </span>
          <span className="r">
            <i style={{ background: 'var(--c-approved)' }} />
            Approved <b>{count(h.approved)}</b>
          </span>
          <span className="r">
            <i style={{ background: 'var(--c-rejected)' }} />
            Rejected <b>{count(h.rejected)}</b>
          </span>
          <span className="r muted">
            Rejection rate <b>{h.approved + h.rejected ? percent(h.rejected / (h.approved + h.rejected)) : '—'}</b>
          </span>
        </div>
      )}
    </div>
  )
}

export function TimelineTable({ data }: { data: Timeline }) {
  const rows = data.buckets.filter((b) => b.approved + b.rejected > 0).reverse()
  return (
    <div className="table-wrap" style={{ maxHeight: 240 }}>
      <table className="data-table">
        <thead>
          <tr>
            <th>From</th>
            <th className="num">Approved</th>
            <th className="num">Rejected</th>
            <th className="num">Rejection rate</th>
          </tr>
        </thead>
        <tbody>
          {rows.map((b) => (
            <tr key={b.start}>
              <td className="when">{new Date(b.start).toLocaleString([], { hour12: false })}</td>
              <td className="num">{count(b.approved)}</td>
              <td className="num">{count(b.rejected)}</td>
              <td className="num">{percent(b.rejected / (b.approved + b.rejected))}</td>
            </tr>
          ))}
          {rows.length === 0 && (
            <tr>
              <td colSpan={4} className="empty">
                No swipes in this window
              </td>
            </tr>
          )}
        </tbody>
      </table>
    </div>
  )
}
