import { useState } from 'react'
import { api, CARD_STATUSES, type Card, type CardStatus } from '../api'
import { ago, count, errorText, money, STATUS_TONE } from '../format'
import { usePoll } from '../hooks'
import AddCardDialog from './AddCardDialog'
import type { SwipeFilter } from './SwipesView'
import { Modal, type Notify } from './ui'

/** Known cards with their swipe counts; change a card's status to see its swipes rejected (or approved again). */
export default function CardsView({ notify, openSwipes, admin }: { notify: Notify; openSwipes: (f: Partial<SwipeFilter>) => void; admin: boolean }) {
  const cards = usePoll(api.cards, [], 5000)
  const [adding, setAdding] = useState(false)
  const [limitOf, setLimitOf] = useState<Card | null>(null)

  const setStatus = async (c: Card, status: CardStatus) => {
    try {
      await api.changeCard(c.id, { status })
      await cards.refresh()
      notify(`•••• ${c.last4} is now ${status}`)
    } catch (e) {
      notify(errorText(e), 'bad')
    }
  }

  return (
    <div className="main">
      <div className="card list">
        <div className="list-head">
          <span className="list-title">Cards</span>
          <span className="muted small">{cards.data ? `${cards.data.length} cards · ${cards.data.filter((c) => c.status === 'ACTIVE').length} active` : ''}</span>
          <div className="spacer" />
          <button onClick={() => cards.refresh()}>↻ Refresh</button>
          {admin ? (
            <button className="primary" onClick={() => setAdding(true)}>
              + Add card
            </button>
          ) : (
            <span className="read-only-note">read-only: an admin can change cards</span>
          )}
        </div>
        {cards.error && <div className="banner bad">{cards.error}</div>}
        <div className="table-wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Card</th>
                <th>Holder</th>
                <th>Status</th>
                <th>Expiry</th>
                <th className="num">Limit / swipe</th>
                <th className="num">Approved</th>
                <th className="num">Rejected</th>
                <th>Last swipe</th>
                <th />
              </tr>
            </thead>
            <tbody>
              {cards.data?.map((c) => (
                <tr key={c.id}>
                  <td>
                    <span className="net">{c.network}</span>
                    <span className="pan">•••• {c.last4}</span>
                  </td>
                  <td className="ellip">{c.holder}</td>
                  <td>
                    <span className={`dot ${STATUS_TONE[c.status]}`} style={{ marginRight: 8 }} />
                    {admin ? (
                      <select className="status-select" value={c.status} onChange={(e) => setStatus(c, e.target.value as CardStatus)} aria-label={`Status of card ending ${c.last4}`}>
                        {CARD_STATUSES.map((s) => (
                          <option key={s} value={s}>
                            {s}
                          </option>
                        ))}
                      </select>
                    ) : (
                      <span className="small">{c.status}</span>
                    )}
                  </td>
                  <td className="when">
                    {c.expiry} {c.expired && <span className="tag warn">expired</span>}
                  </td>
                  <td className="num mono-num">
                    {admin ? (
                      <button className="icon tiny" onClick={() => setLimitOf(c)} title="Change the per-swipe limit">
                        {money(c.txnLimit, 'INR')} ✎
                      </button>
                    ) : (
                      money(c.txnLimit, 'INR')
                    )}
                  </td>
                  <td className="num">{count(c.approved)}</td>
                  <td className={`num ${c.rejected ? 'bad-text' : ''}`}>{count(c.rejected)}</td>
                  <td className="when">{ago(c.lastSwipeAt)}</td>
                  <td>
                    <button className="tiny" onClick={() => openSwipes({ cardId: c.id })}>
                      Swipes →
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <div className="status-line">Card numbers are never stored: EDS keeps a SHA-256 hash for look-ups and the last four digits.</div>
      </div>

      {adding && (
        <AddCardDialog
          onClose={() => setAdding(false)}
          onAdded={async (last4) => {
            await cards.refresh()
            notify(`Card •••• ${last4} added`)
          }}
        />
      )}
      {limitOf && <LimitDialog card={limitOf} onClose={() => setLimitOf(null)} onSaved={async () => { await cards.refresh(); notify(`Limit of •••• ${limitOf.last4} changed`) }} />}
    </div>
  )
}

function LimitDialog({ card, onClose, onSaved }: { card: Card; onClose: () => void; onSaved: () => Promise<void> }) {
  const [value, setValue] = useState(String(card.txnLimit))
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const save = async () => {
    setBusy(true)
    setError(null)
    try {
      await api.changeCard(card.id, { txnLimit: Number(value) })
      await onSaved()
      onClose()
    } catch (e) {
      setError(errorText(e))
      setBusy(false)
    }
  }
  return (
    <Modal title={`Limit of •••• ${card.last4}`} sub="The most one swipe may charge; above it, LIMIT_EXCEEDED" onClose={onClose}>
      <label className="field">
        Per-swipe limit (INR)
        <input type="number" min={1} step="0.01" autoFocus value={value} onChange={(e) => setValue(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && save()} />
      </label>
      {error && <div className="banner bad">{error}</div>}
      <div className="modal-actions">
        <button onClick={onClose}>Cancel</button>
        <button className="primary" disabled={busy || !(Number(value) > 0)} onClick={save}>
          {busy ? 'Saving…' : 'Save'}
        </button>
      </div>
    </Modal>
  )
}
