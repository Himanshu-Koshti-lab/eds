import { useCallback, useEffect, useState } from 'react'
import { api, auth, SIGNED_OUT, type Me } from './api'
import { count, errorText } from './format'
import { readQuery, usePoll, writeQuery } from './hooks'
import CardsView from './components/CardsView'
import DashboardView from './components/DashboardView'
import GeneratorView from './components/GeneratorView'
import Sidebar, { TITLES, type View } from './components/Sidebar'
import Login from './components/Login'
import SwipesView, { type SwipeFilter } from './components/SwipesView'
import { AccountView, UsersView } from './components/UsersView'
import { Toast, type Notify } from './components/ui'

const VIEWS: View[] = ['dashboard', 'swipes', 'cards', 'generator', 'users', 'account']

function filterFromQuery(): SwipeFilter {
  const o = readQuery('outcome')
  const card = readQuery('card')
  return {
    outcome: o === 'APPROVED' || o === 'REJECTED' ? o : '',
    reason: readQuery('reason'),
    cardId: card && /^\d+$/.test(card) ? Number(card) : null,
    last4: '',
  }
}

/** Sign-in gate, as in PGaas: the console is only rendered for a signed-in user. */
export default function App() {
  // undefined: still asking the server; null: signed out.
  const [me, setMe] = useState<Me | null | undefined>(undefined)
  const [notice, setNotice] = useState<string>()

  useEffect(() => {
    auth.me().then(setMe).catch(() => setMe(null))
    const signedOut = () => {
      setMe(null)
      setNotice('Your session ended. Please sign in again.')
    }
    window.addEventListener(SIGNED_OUT, signedOut)
    return () => window.removeEventListener(SIGNED_OUT, signedOut)
  }, [])

  if (me === undefined)
    return (
      <div className="login-screen">
        <p className="muted">
          connecting<span className="cursor" />
        </p>
      </div>
    )
  if (me === null)
    return (
      <Login
        notice={notice}
        onLogin={(m) => {
          setNotice(undefined)
          setMe(m)
        }}
      />
    )
  return (
    <Console
      key={me.username}
      me={me}
      onSignOut={() => {
        void auth.logout().finally(() => {
          setNotice(undefined)
          setMe(null)
        })
      }}
    />
  )
}

function Console({ me, onSignOut }: { me: Me; onSignOut: () => void }) {
  const admin = me.role === 'admin'
  const [view, setView] = useState<View>(() => {
    const v = VIEWS.find((x) => x === readQuery('v')) ?? 'dashboard'
    return v === 'users' && !admin ? 'dashboard' : v
  })
  const [filter, setFilter] = useState<SwipeFilter>(filterFromQuery)
  const [toast, setToast] = useState<{ message: string; tone: 'ok' | 'bad' } | null>(null)
  const notify: Notify = useCallback((message, tone = 'ok') => setToast({ message, tone }), [])
  const consumer = usePoll(api.consumer, [], 3000)
  const c = consumer.data

  useEffect(() => {
    writeQuery({ v: view === 'dashboard' ? '' : view })
    if (view !== 'swipes') writeQuery({ outcome: '', reason: '', card: '' })
  }, [view])

  /** Dashboard and Cards link into Swipes with a filter. */
  const openSwipes = (f: Partial<SwipeFilter>) => {
    const next = { outcome: '', reason: '', cardId: null, last4: '', ...f } as SwipeFilter
    setFilter(next)
    setView('swipes')
  }

  const toggleConsumer = async () => {
    try {
      await (c?.state === 'PAUSED' ? api.resume() : api.pause())
      await consumer.refresh()
      notify(c?.state === 'PAUSED' ? 'Consumer resumed' : 'Consumer paused: events wait on the topic')
    } catch (e) {
      notify(errorText(e), 'bad')
    }
  }

  return (
    <div className="shell">
      <Sidebar view={view} onView={setView} consumer={c} consumerError={consumer.error} me={me} onSignOut={onSignOut} />
      <main className="workspace">
        <header className="topbar">
          <div className="crumbs">
            <span className="crumb-root">EDS</span>
            <span className="crumb-sep">/</span>
            <h1>{TITLES[view]}</h1>
          </div>
          {c && (
            <>
              <span className="pill" title="The topic EDS consumes">
                <b>topic</b> {c.topic}
              </span>
              <span className="pill hide-narrow" title="Consumer group">
                <b>group</b> {c.groupId}
              </span>
              <span className="pill hide-narrow" title="Kafka bootstrap servers">
                <b>kafka</b> {c.bootstrapServers}
              </span>
            </>
          )}
          <div className="spacer" />
          {c && (
            <>
              <span className={`badge ${!c.reachable ? 'bad' : c.state === 'RUNNING' ? 'ok' : 'warn'}`} title={c.error ?? undefined}>
                <span className={`dot ${!c.reachable ? 'bad' : c.state === 'RUNNING' ? 'ok' : 'warn'}`} />
                {!c.reachable ? 'Kafka unreachable' : c.state === 'RUNNING' ? `Consuming · lag ${count(c.lag)}` : c.state === 'PAUSED' ? `Paused · lag ${count(c.lag)}` : 'Stopped'}
              </span>
              {admin && (
                <button onClick={toggleConsumer} disabled={c.state === 'STOPPED'} title="Pause stops reading; events wait on the topic until resumed">
                  {c.state === 'PAUSED' ? '▶ Resume' : '❚❚ Pause'}
                </button>
              )}
            </>
          )}
        </header>

        {consumer.error && !c && <div className="banner bad">Cannot reach the EDS server: {consumer.error}</div>}
        {c && !c.reachable && <div className="banner bad">Kafka at {c.bootstrapServers} is not answering: {c.error}</div>}

        {view === 'dashboard' && <DashboardView lag={c?.lag ?? null} openSwipes={openSwipes} notify={notify} admin={admin} />}
        {view === 'swipes' && <SwipesView initial={filter} onFilter={setFilter} />}
        {view === 'cards' && <CardsView notify={notify} openSwipes={openSwipes} admin={admin} />}
        {view === 'generator' && <GeneratorView notify={notify} admin={admin} />}
        {view === 'users' && admin && <UsersView me={me} notify={notify} />}
        {view === 'account' && <AccountView me={me} />}
      </main>
      {toast && <Toast message={toast.message} tone={toast.tone} onClose={() => setToast(null)} />}
    </div>
  )
}
