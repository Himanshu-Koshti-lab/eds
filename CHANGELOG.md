# Changelog

## 0.1.0 — 2026-12-12

First version.

- Consumes card swipe events from Kafka (`card-swipes`, group `eds`) and validates them: format, duplicate event,
  card number (Luhn), unknown card, card status, expiry, amount, per-swipe limit.
- Saves every outcome with its reason in H2; card numbers are stored only as a hash and last four digits.
- Dashboard (totals, rejection rate, lag, swipes over time, rejections by reason), Swipes, Cards (change status and
  limit, add cards) and a test generator.
- Pause / resume the consumer; consumer lag per partition.
- Unit tests for the rules; an integration test through a real Kafka (Testcontainers).
