# Validation

Each record on the topic goes through these checks in order. The first one that fails is the rejection reason; a
swipe that passes all of them is **APPROVED**. Every outcome is saved, rejected ones included.

| # | Reason | Rejected when |
|---|--------|---------------|
| 1 | `MALFORMED_EVENT` | Not JSON, not an object, or `eventId`, `cardNumber`, `amount`, `currency` (3 letters) or `merchant` is missing or has the wrong type; `timestamp` is not ISO-8601 |
| 2 | `DUPLICATE_EVENT` | An earlier swipe already has this `eventId` |
| 3 | `INVALID_CARD_NUMBER` | Not 12 to 19 digits (spaces and dashes allowed), or fails the Luhn check |
| 4 | `UNKNOWN_CARD` | No card with this number |
| 5 | `CARD_INACTIVE` | Card status `INACTIVE` (not activated) |
| 5 | `CARD_BLOCKED` | Card status `BLOCKED` |
| 5 | `CARD_LOST_STOLEN` | Card status `LOST_STOLEN` |
| 5 | `CARD_CLOSED` | Card status `CLOSED` |
| 6 | `CARD_EXPIRED` | The swipe's month (UTC) is after the card's expiry month |
| 7 | `EXPIRY_MISMATCH` | The event has an `expiry` (MM/YY) that is not the card's |
| 8 | `INVALID_AMOUNT` | Zero, negative, or more than 2 decimal places |
| 9 | `LIMIT_EXCEEDED` | Above the card's per-swipe limit |

Notes:

- **Swipe time** is the event's `timestamp`, else the Kafka record's timestamp.
- **Redelivery is not a duplicate.** Each swipe row keeps its topic, partition and offset (unique together). A
  record read again after a restart or rebalance is skipped, so it is not counted twice. The same `eventId` in a
  *different* record is a `DUPLICATE_EVENT`.
- **Card numbers are never stored.** Cards are found by the SHA-256 hash of the number; swipes keep the last four
  digits. A malformed event's payload is not stored either (it may hold a card number): only what was wrong with it.
- **Errors in EDS itself** (e.g. the database is down) are retried 3 times, a second apart, then logged and skipped,
  so one record cannot stop its partition.

## Test cards

An empty database is seeded with 12 made-up test cards (Luhn-valid numbers, not real accounts), see
`backend/src/main/java/dev/eds/card/TestCards.java`: 7 usable, 1 expired, and one each `INACTIVE`, `BLOCKED`,
`LOST_STOLEN`, `CLOSED`. The test generator uses the same cards. `make reset-db` deletes the database; the cards are
seeded again on the next start.
