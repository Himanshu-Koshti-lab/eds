import { useEffect, useState } from 'react'
import type { ConsumerStatus, Me } from '../api'
import { count } from '../format'
import { ThemeSwitch, ThemeToggle } from '../theme'

export type View = 'dashboard' | 'swipes' | 'cards' | 'generator' | 'users' | 'account'

export const TITLES: Record<View, string> = {
  dashboard: 'Dashboard',
  swipes: 'Swipes',
  cards: 'Cards',
  generator: 'Test generator',
  users: 'Users',
  account: 'Account',
}

const GROUPS: { label: string; items: { id: View; glyph: string; hint: string }[] }[] = [
  { label: 'Overview', items: [{ id: 'dashboard', glyph: '◰', hint: 'Swipes, rejections and reasons over time' }] },
  {
    label: 'Data',
    items: [
      { id: 'swipes', glyph: '≡', hint: 'Every processed event, approved or rejected, with the reason' },
      { id: 'cards', glyph: '▭', hint: 'Known cards: status, limit, swipe counts; block or activate' },
    ],
  },
  { label: 'Development', items: [{ id: 'generator', glyph: '↥', hint: 'Write test swipe events to the topic' }] },
  { label: 'Admin', items: [{ id: 'users', glyph: '⚇', hint: 'Logins and roles' }] },
]

const KEY = 'eds.sidebar'

function initiallyCollapsed() {
  try {
    return localStorage.getItem(KEY) === 'collapsed'
  } catch {
    return false
  }
}

/** Left rail: brand, views, the consumer's state, theme. Collapses to icons (button or the [ key). */
export default function Sidebar({
  view,
  onView,
  consumer,
  consumerError,
  me,
  onSignOut,
}: {
  view: View
  onView: (v: View) => void
  consumer: ConsumerStatus | null
  consumerError: string | null
  me: Me
  onSignOut: () => void
}) {
  const admin = me.role === 'admin'
  const [collapsed, setCollapsed] = useState(initiallyCollapsed)
  const toggle = () =>
    setCollapsed((c) => {
      try {
        localStorage.setItem(KEY, c ? 'expanded' : 'collapsed')
      } catch {
        // storage blocked: the choice lasts for this page only
      }
      return !c
    })

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      const t = e.target as HTMLElement
      if (e.key !== '[' || e.ctrlKey || e.metaKey || e.altKey || t.closest('input, textarea, select, [contenteditable]')) return
      toggle()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [])

  const tone = !consumer ? (consumerError ? 'bad' : 'none') : !consumer.reachable ? 'bad' : consumer.state === 'RUNNING' ? 'ok' : 'warn'

  return (
    <aside className={`sidebar ${collapsed ? 'collapsed' : ''}`} aria-label="Sidebar">
      <div className="sb-brand">
        <img src="/favicon.svg" alt="EDS" className="sb-logo" width={32} height={32} title={collapsed ? 'EDS · Event Data Service' : undefined} />
        <div className="sb-brand-text">
          <div className="sb-title">EDS</div>
          <div className="sb-sub">Event Data Service</div>
        </div>
        <button
          className="icon sb-toggle"
          onClick={toggle}
          aria-expanded={!collapsed}
          aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'}
          title={`${collapsed ? 'Expand' : 'Collapse'} sidebar  [`}
        >
          <Chevron left={!collapsed} />
        </button>
      </div>

      <div className="sb-groups">
        {GROUPS.filter((g) => admin || g.label !== 'Admin').map((g) => (
          <div key={g.label} className="sb-group">
            <div className="sb-section">
              <span>{g.label}</span>
            </div>
            <nav className="sb-nav" aria-label={g.label}>
              {g.items.map((n) => (
                <button
                  key={n.id}
                  className={`nav-item ${view === n.id ? 'active' : ''}`}
                  onClick={() => onView(n.id)}
                  title={collapsed ? TITLES[n.id] : n.hint}
                  aria-label={TITLES[n.id]}
                >
                  <span className="nav-glyph">{n.glyph}</span>
                  <span className="nav-label">{TITLES[n.id]}</span>
                  {n.id === 'generator' && <span className="tag accent nav-extra">dev</span>}
                </button>
              ))}
            </nav>
          </div>
        ))}
      </div>

      <div className="sb-foot">
        <div className="consumer-box" title={consumer?.error ?? consumerError ?? undefined}>
          <div className="row">
            <span className={`dot ${tone}`} />
            <span className="strong">Consumer</span>
            <span className="v">{consumer ? (consumer.reachable ? consumer.state.toLowerCase() : 'kafka down') : consumerError ? 'unreachable' : '…'}</span>
          </div>
          <div className="row">
            <span className="k">lag</span>
            <span className="v">{count(consumer?.lag)}</span>
          </div>
          <div className="row">
            <span className="k">processed</span>
            <span className="v" title="Since EDS started">{count(consumer?.processed)}</span>
          </div>
        </div>
        <div className="sb-user" title={collapsed ? `${me.username} (${me.role})` : undefined}>
          <span className="avatar">{me.username.slice(0, 1).toUpperCase()}</span>
          <div className="sb-user-main">
            <div className="sb-user-name">
              {me.username}
              <span className={`tag role ${admin ? 'accent' : ''}`}>{me.role}</span>
            </div>
            <div className="sb-user-cap">{admin ? 'Full access & logins' : 'Read-only access'}</div>
          </div>
        </div>
        {collapsed ? <ThemeToggle /> : <ThemeSwitch />}
        <div className="sb-actions">
          <button className={view === 'account' ? 'active' : ''} onClick={() => onView('account')}>
            Password
          </button>
          <button className="sb-signout" onClick={onSignOut}>
            Sign out
          </button>
        </div>
      </div>
    </aside>
  )
}

function Chevron({ left }: { left: boolean }) {
  return (
    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <rect x="3" y="4" width="18" height="16" rx="2.5" />
      <path d="M9 4v16" />
      <path d={left ? 'M16 10l-2 2 2 2' : 'M13 10l2 2-2 2'} />
    </svg>
  )
}
