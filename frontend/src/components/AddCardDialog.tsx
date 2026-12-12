import { useState } from 'react'
import { api, CARD_STATUSES, type CardStatus } from '../api'
import { errorText } from '../format'
import { Modal } from './ui'

function luhn(digits: string) {
  let sum = 0
  let twice = false
  for (let i = digits.length - 1; i >= 0; i--) {
    let d = digits.charCodeAt(i) - 48
    if (twice) {
      d *= 2
      if (d > 9) d -= 9
    }
    sum += d
    twice = !twice
  }
  return sum % 10 === 0
}

export default function AddCardDialog({ onClose, onAdded }: { onClose: () => void; onAdded: (last4: string) => Promise<void> }) {
  const [number, setNumber] = useState('')
  const [holder, setHolder] = useState('')
  const [expiry, setExpiry] = useState('')
  const [limit, setLimit] = useState('50000')
  const [status, setStatus] = useState<CardStatus>('ACTIVE')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  const digits = number.replace(/[\s-]/g, '')
  const numberOk = /^\d{12,19}$/.test(digits) && luhn(digits)
  const expiryOk = /^(\d{4}-(0[1-9]|1[0-2])|(0[1-9]|1[0-2])\/\d{2})$/.test(expiry)
  const ready = numberOk && holder.trim() && expiryOk && Number(limit) > 0

  const save = async () => {
    setBusy(true)
    setError(null)
    try {
      await api.addCard({ cardNumber: digits, holder: holder.trim(), expiry, txnLimit: Number(limit), status })
      await onAdded(digits.slice(-4))
      onClose()
    } catch (e) {
      setError(errorText(e))
      setBusy(false)
    }
  }

  return (
    <Modal title="Add card" sub="Use test numbers only. EDS stores a hash of the number and its last four digits." onClose={onClose}>
      <label className="field">
        Card number
        <input autoFocus value={number} onChange={(e) => setNumber(e.target.value)} placeholder="4111 1111 1111 1111" aria-invalid={digits.length >= 12 && !numberOk} autoComplete="off" />
        {digits.length >= 12 && !numberOk && <span className="hint bad-text">Not a valid card number (12 to 19 digits, Luhn check)</span>}
      </label>
      <label className="field">
        Holder
        <input value={holder} onChange={(e) => setHolder(e.target.value)} placeholder="Test Holder" maxLength={80} />
      </label>
      <div className="field-row">
        <label className="field">
          Expiry
          <input value={expiry} onChange={(e) => setExpiry(e.target.value)} placeholder="08/29 or 2029-08" aria-invalid={expiry !== '' && !expiryOk} />
        </label>
        <label className="field">
          Limit per swipe (INR)
          <input type="number" min={1} value={limit} onChange={(e) => setLimit(e.target.value)} />
        </label>
      </div>
      <label className="field">
        Status
        <select value={status} onChange={(e) => setStatus(e.target.value as CardStatus)}>
          {CARD_STATUSES.map((s) => (
            <option key={s}>{s}</option>
          ))}
        </select>
      </label>
      {error && <div className="banner bad">{error}</div>}
      <div className="modal-actions">
        <button onClick={onClose}>Cancel</button>
        <button className="primary" disabled={!ready || busy} onClick={save}>
          {busy ? 'Adding…' : 'Add card'}
        </button>
      </div>
    </Modal>
  )
}
