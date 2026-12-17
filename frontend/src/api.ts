export type Outcome = 'APPROVED' | 'REJECTED'
export type CardStatus = 'ACTIVE' | 'INACTIVE' | 'BLOCKED' | 'LOST_STOLEN' | 'CLOSED'
export const CARD_STATUSES: CardStatus[] = ['ACTIVE', 'INACTIVE', 'BLOCKED', 'LOST_STOLEN', 'CLOSED']

export interface ReasonInfo {
  reason: string
  label: string
  description: string
}

export interface ReasonCount extends ReasonInfo {
  count: number
}

export interface Summary {
  since: string | null
  now: string
  total: number
  approved: number
  rejected: number
  rejectionRate: number
  approvedAmount: { currency: string; amount: number }[]
  reasons: ReasonCount[]
  cards: number
  activeCards: number
  firstAt: string | null
  lastAt: string | null
  lastMinute: number
}

export interface Bucket {
  start: string
  approved: number
  rejected: number
}

export interface Timeline {
  bucketMinutes: number
  buckets: Bucket[]
}

export interface Swipe {
  id: number
  eventId: string | null
  cardId: number | null
  last4: string | null
  merchant: string | null
  merchantCategory: string | null
  terminalId: string | null
  amount: number | null
  currency: string | null
  eventTime: string | null
  processedAt: string
  outcome: Outcome
  reason: string | null
  reasonLabel: string | null
  detail: string | null
  partition: number
  offset: number
}

export interface Card {
  id: number
  last4: string
  network: string
  holder: string
  status: CardStatus
  expiry: string
  expired: boolean
  txnLimit: number
  createdAt: string
  updatedAt: string
  approved: number
  rejected: number
  lastSwipeAt: string | null
}

export interface ConsumerStatus {
  bootstrapServers: string
  topic: string
  groupId: string
  state: 'RUNNING' | 'PAUSED' | 'STOPPED'
  processed: number
  reachable: boolean
  error: string | null
  lag: number | null
  partitions: { partition: number; end: number; committed: number | null; lag: number | null }[]
  /** Set while the consumer waits for the database: the same record is retried until it can be saved. */
  databaseWaitSince: string | null
  databaseError: string | null
  /** Records sent to the dead-letter topic (card-swipes.eds.dlt) since start-up. */
  deadLettered: number
}

/** Approved swipes going to card-swipes-approved, as ERS allows. */
export interface PublishStatus {
  state: 'NO_KEY' | 'CHECKING' | 'APPROVED' | 'DENIED' | 'NOT_DIRECT' | 'UNREACHABLE'
  topic: string | null
  event: string | null
  version: number | null
  registration: number | null
  /** Approved swipes not published yet; -1 when the database cannot be read. */
  backlog: number
  published: number
  lastPublishedAt: string | null
  error: string | null
  checkedAt: string | null
}

export interface GeneratorStatus {
  enabled: boolean
  running: boolean
  maxRate: number
  rate: number | null
  invalidPercent: number | null
  startedAt: string | null
  sent: number
  failed: number
  lastError: string | null
}

export interface SwipeQuery {
  outcome?: Outcome | ''
  reason?: string
  cardId?: number | null
  last4?: string
  before?: number
  limit?: number
}

/** Fired when the API says the session is gone; the app then shows the sign-in page. */
export const SIGNED_OUT = 'eds:signed-out'

/** The double-submit CSRF token: the server sets the XSRF-TOKEN cookie, every change echoes it back. */
async function csrfToken(): Promise<string> {
  const read = () => document.cookie.split('; ').find((c) => c.startsWith('XSRF-TOKEN='))?.slice('XSRF-TOKEN='.length)
  let token = read()
  if (!token) {
    await fetch('/api/auth/csrf', { cache: 'no-store' })
    token = read()
  }
  return decodeURIComponent(token ?? '')
}

/** Calls the API. Changes carry the CSRF header; a 401 outside /api/auth signs the UI out. */
async function request<T>(method: string, path: string, json?: unknown): Promise<T> {
  const headers: Record<string, string> = {}
  if (json !== undefined) headers['Content-Type'] = 'application/json'
  if (method !== 'GET') headers['X-XSRF-TOKEN'] = await csrfToken()
  const res = await fetch(path, { method, headers, cache: 'no-store', body: json === undefined ? undefined : JSON.stringify(json) })
  if (!res.ok) {
    if (res.status === 401 && !path.startsWith('/api/auth/')) window.dispatchEvent(new Event(SIGNED_OUT))
    let msg = `${res.status} ${res.statusText}`
    try {
      const body = await res.json()
      if (body?.message) msg = body.message
    } catch {
      /* not JSON */
    }
    throw new Error(msg)
  }
  return (res.status === 204 || res.status === 201 ? null : await res.json()) as T
}

/**
 * Fetches a fresh single-use nonce and EDS's RSA public key from /api/auth/challenge and returns an encrypter for
 * `nonce + "\n" + password` (RSA-OAEP, SHA-256). Requests then carry only ciphertext, which only EDS can decrypt and
 * which can't be replayed. Passwords never leave the browser in plain text.
 */
async function challenge(): Promise<(password: string) => Promise<string>> {
  if (!window.crypto?.subtle) {
    throw new Error('Secure sign-in needs HTTPS (or localhost): the browser disables Web Crypto on plain HTTP.')
  }
  const { publicKey, nonce } = await request<{ publicKey: string; nonce: string }>('GET', '/api/auth/challenge')
  const key = await crypto.subtle.importKey(
    'spki',
    Uint8Array.from(atob(publicKey), (c) => c.charCodeAt(0)),
    { name: 'RSA-OAEP', hash: 'SHA-256' },
    false,
    ['encrypt'],
  )
  return async (password: string) => {
    const cipher = await crypto.subtle.encrypt({ name: 'RSA-OAEP' }, key, new TextEncoder().encode(`${nonce}\n${password}`))
    // Base64 only makes the ciphertext fit in JSON; it hides nothing by itself.
    let bin = ''
    for (const b of new Uint8Array(cipher)) bin += String.fromCharCode(b)
    return btoa(bin)
  }
}

export type Role = 'viewer' | 'admin'

export interface Me {
  username: string
  role: Role
  /** How this login signs in: a password, or "Sign in with Heimdall" (no password to change here). */
  provider: 'password' | 'heimdall'
}

export interface User {
  username: string
  role: Role
  createdAt: string
  locked: boolean
  /** Signs in with Heimdall: no password, and the role comes from the server's Heimdall lists. */
  heimdall: boolean
}

/** Development only (EDS_DEV_LOGIN): logins offered on the sign-in page. */
export interface DevAccount {
  username: string
  role: Role
  password: string
}

/** Starts "Sign in with Heimdall" (a full-page redirect, handled by the server). */
export const HEIMDALL_SIGN_IN_URL = '/oauth2/authorization/heimdall'

export const auth = {
  /** What the login page offers besides passwords. */
  options: () => request<{ heimdall: boolean }>('GET', '/api/auth/options').catch(() => ({ heimdall: false })),
  me: () => request<Me>('GET', '/api/auth/me'),
  login: async (username: string, password: string) => {
    const encrypt = await challenge()
    return request<Me>('POST', '/api/auth/login', { username, credential: await encrypt(password) })
  },
  logout: () => request<void>('POST', '/api/auth/logout'),
  /** Both passwords are encrypted under the same single-use nonce; the request holds only ciphertext. */
  changePassword: async (current: string, next: string) => {
    const encrypt = await challenge()
    return request<void>('POST', '/api/auth/password', { current: await encrypt(current), next: await encrypt(next) })
  },
  /** [] when dev login is off (the server answers 404). */
  devAccounts: () => request<DevAccount[]>('GET', '/api/auth/dev-accounts').catch(() => [] as DevAccount[]),
}

export const users = {
  list: () => request<User[]>('GET', '/api/users'),
  create: async (username: string, password: string, role: Role) => {
    const encrypt = await challenge()
    return request<void>('POST', '/api/users', { username, credential: await encrypt(password), role })
  },
  setPassword: async (username: string, password: string) => {
    const encrypt = await challenge()
    return request<void>('PUT', `/api/users/${encodeURIComponent(username)}/password`, { credential: await encrypt(password) })
  },
  setRole: (username: string, role: Role) => request<void>('PUT', `/api/users/${encodeURIComponent(username)}/role`, { role }),
  remove: (username: string) => request<void>('DELETE', `/api/users/${encodeURIComponent(username)}`),
}

const get = <T>(path: string) => request<T>('GET', path)

export const api = {
  summary: (minutes: number) => get<Summary>(`/api/stats?minutes=${minutes}`),
  timeline: (minutes: number) => get<Timeline>(`/api/stats/timeline?minutes=${minutes}`),
  clearStats: () => request<void>('DELETE', '/api/stats'),
  reasons: () => get<ReasonInfo[]>('/api/reasons'),

  swipes: (q: SwipeQuery) => {
    const p = new URLSearchParams()
    if (q.outcome) p.set('outcome', q.outcome)
    if (q.reason) p.set('reason', q.reason)
    if (q.cardId != null) p.set('cardId', String(q.cardId))
    if (q.last4) p.set('last4', q.last4)
    if (q.before) p.set('before', String(q.before))
    p.set('limit', String(q.limit ?? 100))
    return get<Swipe[]>(`/api/swipes?${p}`)
  },

  cards: () => get<Card[]>('/api/cards'),
  addCard: (body: { cardNumber: string; holder: string; expiry: string; txnLimit: number; status: CardStatus }) =>
    request<void>('POST', '/api/cards', body),
  changeCard: (id: number, body: { status?: CardStatus; txnLimit?: number }) => request<void>('PATCH', `/api/cards/${id}`, body),

  consumer: () => get<ConsumerStatus>('/api/consumer'),
  publish: () => get<PublishStatus>('/api/publish'),
  pause: () => request<ConsumerStatus>('POST', '/api/consumer/pause'),
  resume: () => request<ConsumerStatus>('POST', '/api/consumer/resume'),

  generator: () => get<GeneratorStatus>('/api/dev/generator'),
  startGenerator: (rate: number, invalidPercent: number) =>
    request<GeneratorStatus>('POST', '/api/dev/generator/start', { rate, invalidPercent }),
  stopGenerator: () => request<GeneratorStatus>('POST', '/api/dev/generator/stop'),
  send: (scenario: string, count: number) =>
    request<GeneratorStatus>('POST', `/api/dev/generator/send?scenario=${scenario}&count=${count}`),
}
