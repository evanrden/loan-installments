-- Listing payments loads their allocations by payment_id; without an index that is a full scan.
CREATE INDEX payment_allocations_payment_id ON payment_allocations (payment_id);
