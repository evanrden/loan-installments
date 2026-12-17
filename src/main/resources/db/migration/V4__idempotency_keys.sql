-- Every payment carries the key its client chose. A retry with the same key finds this row and
-- gets the original payment back instead of paying twice. The unique index is the last line of
-- defence if two copies ever race past the application check.

ALTER TABLE payments ADD COLUMN idempotency_key VARCHAR(100);

UPDATE payments SET idempotency_key = 'before-keys-' || id;

ALTER TABLE payments
    ALTER COLUMN idempotency_key SET NOT NULL,
    ADD CONSTRAINT payments_idempotency_key_unique UNIQUE (idempotency_key);
