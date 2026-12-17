-- Late fees are stored as they are counted, together with the day they were counted up to.
-- A payment first brings the count up to today, then pays late fee -> interest -> principal.

ALTER TABLE installments
    ADD COLUMN late_fee_charged         BIGINT NOT NULL DEFAULT 0 CHECK (late_fee_charged >= 0),
    ADD COLUMN late_fee_paid            BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN late_fee_counted_through DATE;

UPDATE installments SET late_fee_counted_through = due_date;

ALTER TABLE installments
    ALTER COLUMN late_fee_counted_through SET NOT NULL,
    ADD CONSTRAINT late_fee_paid_within_charged CHECK (late_fee_paid BETWEEN 0 AND late_fee_charged);

ALTER TABLE payment_allocations
    ADD COLUMN late_fee BIGINT NOT NULL DEFAULT 0 CHECK (late_fee >= 0),
    DROP CONSTRAINT payment_allocations_check,
    ADD CONSTRAINT allocation_not_empty CHECK (late_fee + interest + principal > 0);
