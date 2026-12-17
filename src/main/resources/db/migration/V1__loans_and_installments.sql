-- Amounts are whole rupiah in BIGINT columns, so there is never a rounding question in the database.

CREATE TABLE loans (
    id                   BIGSERIAL PRIMARY KEY,
    principal            BIGINT        NOT NULL CHECK (principal > 0),
    tenor_months         INTEGER       NOT NULL CHECK (tenor_months BETWEEN 1 AND 60),
    monthly_rate_percent NUMERIC(5, 2) NOT NULL CHECK (monthly_rate_percent >= 0),
    start_date           DATE          NOT NULL,
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE TABLE installments (
    id             BIGSERIAL PRIMARY KEY,
    loan_id        BIGINT  NOT NULL REFERENCES loans (id),
    number         INTEGER NOT NULL CHECK (number >= 1),
    due_date       DATE    NOT NULL,
    principal_due  BIGINT  NOT NULL CHECK (principal_due >= 0),
    interest_due   BIGINT  NOT NULL CHECK (interest_due >= 0),
    principal_paid BIGINT  NOT NULL DEFAULT 0 CHECK (principal_paid BETWEEN 0 AND principal_due),
    interest_paid  BIGINT  NOT NULL DEFAULT 0 CHECK (interest_paid BETWEEN 0 AND interest_due),
    UNIQUE (loan_id, number)
);
