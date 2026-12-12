# EDS — Event Data Service

EDS consumes card swipe events from Kafka and validates each one: does the card exist, is it active, not expired,
is the amount valid and under the card's limit. It saves the result of every swipe (approved, or rejected with a
reason) in a database (H2 for now), and shows how many swipes there were, how many were rejected and why, in a
React UI.

![Dashboard](docs/screenshots/dashboard.png)

- **Dashboard**: swipes, approved, rejected, rejection rate, consumer lag; swipes over time (approved vs rejected);
  rejections by reason (click one to see those swipes). Window: 15m · 1h · 6h · 24h · all. Refreshes every 2 s.
- **Swipes**: every processed event, newest first, filtered by outcome, reason, card or last four digits; live.
- **Cards**: known cards with their swipe counts; change a card's status (block it, report it lost…) or limit and
  watch its swipes get rejected.
- **Test generator** (development): a steady stream of events at N/s with a share built to be rejected, or one
  event of a chosen kind.
- Pause / resume the consumer from the top bar.
- **Sign-in** with two roles, **admin** and **viewer** (read-only), and a one-click dev login: see
  [docs/security.md](docs/security.md).

Stack: Spring Boot 4.2 (Java 25, Spring Kafka, Spring Data JPA, H2) + React 19 / Vite 8 / TypeScript, the same
design system as Hawkeye.

## Run it

Needs Java 25, Node 24 and Docker. EDS uses the local 3-broker Kafka from the Hawkeye repo (`HAWKEYE_DIR`, default `../hawkeye`)
(localhost:19092, :29092, :39092), so Hawkeye can show the `card-swipes` topic and the `eds` group too.

```sh
make kafka       # start the shared local Kafka (Hawkeye's docker compose)
make backend     # API on :8097, test generator on
make frontend    # UI on http://localhost:5175
```

Sign in with one of the dev logins on the sign-in page (`admin` / `admin-dev-password`, `viewer` /
`viewer-dev-password`), then **Test generator → Start**, and watch the dashboard.

Or as one jar (`make build && EDS_ADMIN_PASSWORD=... make run`, http://localhost:8097; the first start needs
`EDS_ADMIN_PASSWORD` to create the admin), or in Docker (`make kafka && make up`).
`make test` runs the backend tests (one starts its own Kafka in Docker) and the UI type check and lint.

## Event format

JSON, one event per Kafka record, on the topic `card-swipes`:

```json
{
  "eventId": "7f0c2a6e-3c1b-4a55-9d1e-2b8f0f6a9c11",
  "cardNumber": "4111111111111111",
  "expiry": "08/29",
  "amount": 1250.00,
  "currency": "INR",
  "merchant": "Corner Grocery",
  "merchantCategory": "5411",
  "terminalId": "T-1001",
  "timestamp": "2026-12-12T10:15:00Z"
}
```

`expiry`, `merchantCategory`, `terminalId` and `timestamp` are optional. Validation and the rejection reasons are in
[docs/validation.md](docs/validation.md).

## Docs

- [Validation rules and rejection reasons](docs/validation.md)
- [Sign-in and roles](docs/security.md)
- [Architecture and data model](docs/architecture.md)
- [Configuration](docs/configuration.md)
- [HTTP API](docs/api.md)
- [Changelog](CHANGELOG.md)
