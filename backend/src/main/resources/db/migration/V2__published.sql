-- Approved swipes are published to card-swipes-approved (event card-swipe-approved, registered in ERS). The swipe
-- row is its own outbox: published_at is set once Kafka acknowledged the record. Publishing starts with this release:
-- swipes approved before it are marked as already published.
ALTER TABLE swipe ADD COLUMN published_at timestamp(6) with time zone;
UPDATE swipe SET published_at = processed_at WHERE outcome = 'APPROVED';
CREATE INDEX ix_swipe_unpublished ON swipe (id) WHERE outcome = 'APPROVED' AND published_at IS NULL;
