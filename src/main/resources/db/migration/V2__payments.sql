-- Every payment is kept, together with how it was split across installments,
-- so "where did my money go?" always has an answer.

CREATE TABLE payments (
    id      BIGSERIAL PRIMARY KEY,
    loan_id BIGINT      NOT NULL REFERENCES loans (id),
    amount  BIGINT      NOT NULL CHECK (amount > 0),
    paid_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX payments_loan_id ON payments (loan_id);

CREATE TABLE payment_allocations (
    id             BIGSERIAL PRIMARY KEY,
    payment_id     BIGINT  NOT NULL REFERENCES payments (id),
    installment_id BIGINT  NOT NULL REFERENCES installments (id),
    interest       BIGINT  NOT NULL CHECK (interest >= 0),
    principal      BIGINT  NOT NULL CHECK (principal >= 0),
    CHECK (interest + principal > 0)
);
