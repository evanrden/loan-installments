# loan-installments

A small REST API for consumer installment loans, in Java 21 and Spring Boot with PostgreSQL.
It creates a loan and its monthly schedule, takes payments, charges late fees on overdue
months, and makes sure a payment is never lost or taken twice.

I built it to practise the parts of a lending backend where a mistake costs someone money:
rounding, the order a payment is applied in, two payments arriving at once, and a phone app
retrying a payment after a timeout. Each of those has tests that run against a real PostgreSQL.

## What it does

| Endpoint | What happens |
|---|---|
| `POST /loans` | Creates a loan and its monthly schedule (flat interest, whole rupiah) |
| `GET /loans/{id}` | The loan as of today: what's paid, what's left, late fees, `OVERDUE` months |
| `POST /loans/{id}/payments` | Takes a payment. Needs an `Idempotency-Key` header |
| `GET /loans/{id}/payments` | Every payment and where its money went |

Errors come back as JSON problem details: `400` for a bad request (including a start date in the
past), `404` for an unknown loan, `409` for an idempotency key reused for a different payment,
`422` for paying more than is owed, and `503` (`"retryable": true`) when another payment has held
the loan for more than 5 seconds.

## Example

Rp 1.000.000 over 3 months at 2.6% a month (flat):

```http
POST /loans
{"principal": 1000000, "tenorMonths": 3, "monthlyRatePercent": 2.6, "startDate": "2027-01-10"}
```

```json
{
  "id": 1, "totalToRepay": 1078000, "outstanding": 1078000,
  "installments": [
    {"number": 1, "dueDate": "2027-02-10", "principalDue": 333333, "interestDue": 26000, "totalDue": 359333, "status": "UNPAID"},
    {"number": 2, "dueDate": "2027-03-10", "principalDue": 333333, "interestDue": 26000, "totalDue": 359333, "status": "UNPAID"},
    {"number": 3, "dueDate": "2027-04-10", "principalDue": 333334, "interestDue": 26000, "totalDue": 359334, "status": "UNPAID"}
  ]
}
```

1.000.000 doesn't split into three whole rupiah, so the last month takes the extra rupiah and
the months always add up to exactly the loan.

On 20 February the first month is 10 days late. The late fee is 0.1% a day of what's unpaid on
that month: 359.333 x 0.1% x 10 = 3.593. Then Rp 400.000 is paid:

```http
POST /loans/1/payments
Idempotency-Key: 7b1e0c2a-tap-1
{"amount": 400000}
```

```json
{
  "id": 1, "loanId": 1, "amount": 400000, "paidAt": "2027-02-20T05:00:00Z",
  "allocations": [
    {"installment": 1, "lateFee": 3593, "interest": 26000, "principal": 333333},
    {"installment": 2, "lateFee": 0, "interest": 26000, "principal": 11074}
  ]
}
```

The oldest month is paid first, and inside a month the order is late fee, interest, principal.
Sending the same request again with the same key returns this same payment with
`Idempotent-Replayed: true`, and nothing is charged a second time.

(These responses are real output from the API, shortened.)

## Decisions worth explaining

- **Money is whole rupiah in `long` / `BIGINT`, rates are `BigDecimal` / `NUMERIC`.** Never
  `double`: `0.1 + 0.2` is `0.30000000000000004` in Java.
- **Amounts must be whole numbers.** By default Jackson turns `{"amount": 1000.9}` into 1000 and
  `"5000"` into 5000 without saying anything. Both are now a `400`.
- **The loan row is locked while a payment is applied** (`SELECT ... FOR UPDATE`). Before the lock
  a test sent 8 payments of 10.000 at once: all 8 were recorded, but only 10.000 reached the
  loan. With 8 x 200.000 on a loan owing 1.078.000, all 8 were accepted. Both tests now pass:
  every payment is credited, and exactly 5 of the 200.000 payments are accepted.
- **Idempotency keys.** The client makes up one key per payment and sends it again on a retry.
  The lookup happens after the lock, so even 8 copies arriving at the same moment are paid once.
  The lock only covers one loan, though: the same key sent to two different loans at the same
  moment got past the check twice, and the unique index stopped the second insert with a database
  error (a 500). That case is now caught and answered with the same `409` as any reused key.
- **A lock wait has a limit.** A payment waits at most 5 seconds for a busy loan, then gets a `503`
  telling the client to retry. Nothing was paid, and the idempotency key makes the retry safe.
- **Late fees without a nightly job.** Each month stores how much late fee was counted and up to
  which day. A payment first brings the count up to today, then pays. The unpaid amount only
  changes when a payment comes in, so this gives the same result as counting every day. Reading
  a loan shows today's fee but saves nothing.
- **The database checks the money too:** `principal > 0`, paid never more than due, late fee
  paid never more than charged, one payment per idempotency key.
- **Late fee rates are settings** (`loans.late-fee.daily-percent`, `loans.late-fee.cap-percent`).
  The defaults (0.1% a day, capped at 10% of the month) are examples, not a regulator's numbers.
  They are checked when the app starts. Before that check, a missing setting went unnoticed until
  the first overdue payment crashed.
- **No back-dated loans.** A start date before today used to be accepted, and the loan was born
  overdue with late fees.
- **Listing payments is a fixed number of queries.** It used to take one extra query per payment
  (13 for 10 payments); an entity graph loads them together, and a test counts the queries.

## Running it

Needs Java 21 and PostgreSQL. Create an empty database called `loans`, then:

```bash
export DB_PASSWORD=...        # and DB_URL / DB_USER if they differ from the defaults
./mvnw spring-boot:run        # Flyway creates the tables on start
```

Defaults: `jdbc:postgresql://localhost:5432/loans`, user `postgres`.

## Tests

```bash
./mvnw test
```

64 tests. The ones that need a database start a real PostgreSQL 18 from a Maven dependency
([zonky embedded-postgres](https://github.com/zonkyio/embedded-postgres)), so there's nothing to
install and no Docker. A test clock lets the tests say "today is 12 March" to check late fees,
and every test starts on a fixed date, so the results don't change as the real calendar moves.
GitHub Actions runs them on every push.

Each fix above was checked the same way: remove it, watch its test fail, put it back.

## Code layout

```
schedule/   ScheduleCalculator: the monthly split (plain Java, no database)
loan/       Loan and Installment entities, POST /loans, GET /loans/{id}
payment/    PaymentAllocator (where the money goes), PaymentService, idempotency
latefee/    LateFeePolicy: the daily fee and its cap
db/migration/V1..V5: the schema, as Flyway SQL migrations
```

## License

MIT
