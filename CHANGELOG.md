# Changelog

## Unreleased

- Kafka in kind: the dev overlay uses the Strimzi Kafka in `infra-dev` (`kafka-kafka-bootstrap.infra-dev.svc:9092`,
  deployed from the Hawkeye repo) instead of the Docker brokers attached to the kind network. `make kafka-kind` is
  replaced by `make kafka-ready`, which `make deploy` runs first. Local runs keep the Docker brokers.

## 1.0.0 — 2026-12-12

First major release: card swipe validation from Kafka, the stats UI, and sign-in.

- Sign-in, same design as PGaas: logins in H2 with bcrypt hashes, two roles (**admin**: everything; **viewer**:
  read-only), sessions in the database (hashed tokens, idle and absolute timeouts), passwords sent only encrypted
  (RSA-OAEP with a single-use nonce), CSRF protection, lockout after 5 wrong passwords.
- First admin and viewer from `EDS_ADMIN_PASSWORD` / `EDS_VIEWER_PASSWORD`; EDS refuses to start without any login.
- One-click dev login on the sign-in page (`EDS_DEV_LOGIN`, on in `make backend` and docker compose).
- Users screen for admins (add, change role, reset password, delete) and a change-password screen for everyone.
- The UI hides admin-only controls from viewers; the API returns 403 for them.

## 0.1.0 — 2026-12-12

First version.

- Consumes card swipe events from Kafka (`card-swipes`, group `eds`) and validates them: format, duplicate event,
  card number (Luhn), unknown card, card status, expiry, amount, per-swipe limit.
- Saves every outcome with its reason in H2; card numbers are stored only as a hash and last four digits.
- Dashboard (totals, rejection rate, lag, swipes over time, rejections by reason), Swipes, Cards (change status and
  limit, add cards) and a test generator.
- Pause / resume the consumer; consumer lag per partition.
- Unit tests for the rules; an integration test through a real Kafka (Testcontainers).
