package io.github.evanrden.loans.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.evanrden.loans.TestDatabase;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/** A phone app that times out and sends the same payment again must not pay twice. */
@SpringBootTest
@AutoConfigureMockMvc
class IdempotencyTest extends TestDatabase {

    @Autowired
    MockMvcTester api;

    @Autowired
    PaymentService payments;

    @Autowired
    JdbcTemplate db;

    private long loanId;
    private long otherLoanId;
    private String prefix; // keys are unique across the whole (shared) test database

    private long newLoan() throws Exception {
        MvcTestResult created = api.post().uri("/loans").contentType(MediaType.APPLICATION_JSON).content("""
                {"principal": 1000000, "tenorMonths": 3, "monthlyRatePercent": 2.6, "startDate": "2027-01-10"}
                """).exchange();
        return ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();
    }

    @BeforeEach
    void loans() throws Exception {
        loanId = newLoan();
        otherLoanId = newLoan();
        prefix = java.util.UUID.randomUUID() + "-";
    }

    private MvcTestResult pay(long loan, long amount, String key) {
        var request = api.post().uri("/loans/{id}/payments", loan).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": " + amount + "}");
        if (key != null) {
            request = request.header("Idempotency-Key", key.isBlank() || key.length() > 100 ? key : prefix + key);
        }
        return request.exchange();
    }

    private int paymentRows(long loan) {
        return db.queryForObject("SELECT count(*) FROM payments WHERE loan_id = ?", Integer.class, loan);
    }

    private long paidOnInstallments(long loan) {
        return db.queryForObject(
                "SELECT sum(interest_paid + principal_paid) FROM installments WHERE loan_id = ?", Long.class, loan);
    }

    @Test
    void retryWithTheSameKeyReturnsTheFirstPayment() throws Exception {
        MvcTestResult first = pay(loanId, 100_000, "tap-1");
        MvcTestResult retry = pay(loanId, 100_000, "tap-1");

        assertThat(first).hasStatus(201).hasHeader("Idempotent-Replayed", "false");
        assertThat(retry).hasStatus(201).hasHeader("Idempotent-Replayed", "true");
        Object firstId = JsonPath.read(first.getResponse().getContentAsString(), "$.id");
        assertThat(retry).bodyJson().extractingPath("$.id").isEqualTo(firstId);
        assertThat(paymentRows(loanId)).isEqualTo(1);
        assertThat(paidOnInstallments(loanId)).isEqualTo(100_000);
    }

    @Test
    void differentKeysAreDifferentPayments() {
        pay(loanId, 100_000, "tap-1");
        pay(loanId, 100_000, "tap-2");

        assertThat(paymentRows(loanId)).isEqualTo(2);
        assertThat(paidOnInstallments(loanId)).isEqualTo(200_000);
    }

    @Test
    void sameKeyWithAnotherAmountIsAConflict() {
        pay(loanId, 100_000, "tap-1");

        assertThat(pay(loanId, 150_000, "tap-1")).hasStatus(409);
        assertThat(paidOnInstallments(loanId)).isEqualTo(100_000);
    }

    @Test
    void sameKeyOnAnotherLoanIsAConflict() {
        pay(loanId, 100_000, "tap-1");

        assertThat(pay(otherLoanId, 100_000, "tap-1")).hasStatus(409);
        assertThat(paymentRows(otherLoanId)).isZero();
    }

    @Test
    void refusedPaymentDoesNotUseUpTheKey() {
        // Nothing was saved for the refused overpayment, so the key can be used for a real payment.
        assertThat(pay(loanId, 5_000_000, "tap-1")).hasStatus(422);
        assertThat(pay(loanId, 100_000, "tap-1")).hasStatus(201).hasHeader("Idempotent-Replayed", "false");
    }

    @Test
    void keyIsRequiredAndLimitedInLength() {
        assertThat(pay(loanId, 100_000, null)).hasStatus(400);
        assertThat(pay(loanId, 100_000, " ")).hasStatus(400);
        assertThat(pay(loanId, 100_000, "x".repeat(101))).hasStatus(400);
        assertThat(paymentRows(loanId)).isZero();
    }

    @Test
    void eightCopiesArrivingAtOnceArePaidOnce() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<PaymentResult>> futures = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return payments.pay(loanId, 100_000, prefix + "double-tap");
            }));
        }
        start.countDown();
        List<PaymentResult> results = new ArrayList<>();
        for (Future<PaymentResult> f : futures) {
            results.add(f.get());
        }
        pool.shutdown();

        assertThat(results).filteredOn(r -> !r.replayed()).hasSize(1);
        assertThat(results).extracting(r -> r.payment().id()).containsOnly(results.get(0).payment().id());
        assertThat(paymentRows(loanId)).isEqualTo(1);
        assertThat(paidOnInstallments(loanId)).isEqualTo(100_000);
    }
}
