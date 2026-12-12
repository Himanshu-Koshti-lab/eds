# Architecture

```
Kafka topic card-swipes ──► SwipeListener (1 thread per partition, group "eds")
                                 │
                                 ▼
                            SwipeProcessor ──► EventParser (JSON → SwipeEvent, or why it is malformed)
                                 │         ──► SwipeValidator (the rules in validation.md; looks up cards)
                                 ▼
                         H2: swipe, card tables ◄── StatsService / SwipeService / CardService ◄── REST /api ◄── React UI
                                                                                                     ▲
                       GeneratorService (dev) ──► KafkaTemplate ──► card-swipes                      │
                       ConsumerService ──► Kafka Admin (lag), listener registry (pause/resume) ──────┘
```

- **One record = one transaction**: check the Kafka position was not processed yet, parse, validate, insert the swipe.
  Offsets are committed by Spring Kafka after the records are processed, so a crash re-reads a few records, and the
  unique Kafka position makes that harmless.
- **The topic** is created at start-up when missing (3 partitions, replication 3 by default). The test generator keys
  records by a hash of the card number, so one card's swipes stay on one partition, in order.
- **Stats are computed from the swipe table** (grouped counts), not kept as counters, so they are always consistent with
  the rows and can be cut by any time window. `processed_minute` (minutes since the epoch) makes the timeline a
  plain `GROUP BY` that works the same on H2 and Postgres.

## Data model

`card`

| column | |
|---|---|
| id | |
| pan_hash | SHA-256 of the card number, unique |
| last4, network, holder | |
| status | ACTIVE, INACTIVE, BLOCKED, LOST_STOLEN, CLOSED |
| expiry | `2029-08`: valid through the end of that month |
| txn_limit | the most one swipe may charge |
| created_at, updated_at | |

`swipe`: one row per processed record

| column | |
|---|---|
| id | |
| event_id | from the event (null when it could not be read) |
| card_id, last4 | the matched card, and the number's last four digits |
| merchant, merchant_category, terminal_id, amount, currency, event_time | from the event |
| processed_at, processed_minute | when EDS processed it |
| outcome, reason, detail | APPROVED, or REJECTED with the reason and a short detail |
| topic, kafka_partition, kafka_offset | unique together |

`app_user`: username, password_hash (bcrypt), role (viewer / admin), failed_logins, locked_until, created_at.

`login_session`: token_hash (SHA-256 of the cookie's token), username, created_at, last_seen.

## Moving off H2

Set `EDS_DB_URL` / `EDS_DB_USER` / `EDS_DB_PASSWORD`, add the Postgres driver, and replace `ddl-auto: update` with
Flyway migrations. Nothing in the queries is H2-specific.
