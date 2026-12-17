# HTTP API

Errors are `{"message": "..."}` with a fitting status.

Everything except the sign-in endpoints and `/actuator/health` needs a session (`EDS_SESSION` cookie, from
`/api/auth/login`). Viewers may only `GET`; every change needs an admin and the `X-XSRF-TOKEN` header (the
`XSRF-TOKEN` cookie's value, set by `GET /api/auth/csrf`). See [security.md](security.md).

| Method | Path | |
|---|---|---|
| GET | `/api/auth/challenge` | RSA public key + single-use nonce for encrypting passwords |
| POST | `/api/auth/login` | `{username, credential}`: credential = base64 RSA-OAEP(nonce + "\n" + password); sets the session cookie |
| GET | `/api/auth/options` | `{heimdall}`: whether "Sign in with Heimdall" is on |
| GET | `/oauth2/authorization/heimdall` | starts Sign in with Heimdall (redirect); back on `/`, or `/?signin=not-allowed&sub=…`, `name-taken`, `cancelled`, `failed` |
| POST | `/api/auth/logout` | |
| GET | `/api/auth/me` | `{username, role, provider}`; provider `password` or `heimdall` |
| POST | `/api/auth/password` | `{current, next}`, both encrypted under one challenge |
| GET | `/api/auth/dev-accounts` | dev logins (404 unless `EDS_DEV_LOGIN=true`) |
| GET | `/api/users` | admin: logins |
| POST | `/api/users` | admin: `{username, credential, role}` |
| PUT | `/api/users/{username}/role` | admin: `{role}` |
| PUT | `/api/users/{username}/password` | admin: `{credential}`; signs that user out |
| DELETE | `/api/users/{username}` | admin |

Data:

| Method | Path | |
|---|---|---|
| GET | `/api/stats?minutes=60` | totals, approved, rejected, rejection rate, approved amount by currency, rejections by reason, cards; `minutes=0` = everything |
| GET | `/api/stats/timeline?minutes=60` | approved / rejected per bucket (bucket size picked for at most 120 bars) |
| DELETE | `/api/stats` | delete all swipe history (cards stay; Kafka untouched) |
| GET | `/api/reasons` | every rejection reason with a label and description |
| GET | `/api/swipes?outcome=&reason=&cardId=&last4=&before=&limit=100` | swipes, newest first; `before` = an id, to page back |
| GET | `/api/cards` | cards with approved / rejected counts and last swipe |
| POST | `/api/cards` | `{cardNumber, holder, expiry: "08/29" or "2029-08", txnLimit, status}` |
| PATCH | `/api/cards/{id}` | `{status?, txnLimit?}` |
| GET | `/api/consumer` | topic, group, state (RUNNING / PAUSED / STOPPED), lag per partition, processed since start |
| POST | `/api/consumer/pause`, `/api/consumer/resume` | |
| GET | `/api/dev/generator` | generator status |
| POST | `/api/dev/generator/start` | `{rate, invalidPercent}` |
| POST | `/api/dev/generator/stop` | |
| POST | `/api/dev/generator/send?scenario=CARD_BLOCKED&count=1` | `VALID` or any rejection reason |
| GET | `/actuator/health` | liveness / readiness |

Example:

```sh
curl -s localhost:8097/api/stats?minutes=15 | jq '{total, rejected, rejectionRate, reasons: [.reasons[] | {reason, count}]}'
```
