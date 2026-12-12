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

async function request<T>(method: string, path: string, json?: unknown): Promise<T> {
  const res = await fetch(path, {
    method,
    headers: json === undefined ? {} : { 'Content-Type': 'application/json' },
    body: json === undefined ? undefined : JSON.stringify(json),
  })
  if (!res.ok) {
    let msg = `${res.status} ${res.statusText}`
    try {
      const body = await res.json()
      if (body?.message) msg = body.message
    } catch {
      /* not JSON */
    }
    throw new Error(msg)
  }
  return (res.status === 204 ? null : await res.json()) as T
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
  pause: () => request<ConsumerStatus>('POST', '/api/consumer/pause'),
  resume: () => request<ConsumerStatus>('POST', '/api/consumer/resume'),

  generator: () => get<GeneratorStatus>('/api/dev/generator'),
  startGenerator: (rate: number, invalidPercent: number) =>
    request<GeneratorStatus>('POST', '/api/dev/generator/start', { rate, invalidPercent }),
  stopGenerator: () => request<GeneratorStatus>('POST', '/api/dev/generator/stop'),
  send: (scenario: string, count: number) =>
    request<GeneratorStatus>('POST', `/api/dev/generator/send?scenario=${scenario}&count=${count}`),
}
