package io.github.evanrden.loans.payment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.evanrden.loans.TestDatabase;
import io.github.evanrden.loans.loan.LoanRepository;
import io.github.evanrden.loans.loan.LoanService;
import io.github.evanrden.loans.loan.NewLoan;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;
import org.springframework.transaction.support.TransactionTemplate;

/** The edge cases found in the second bug check. */
@SpringBootTest
@AutoConfigureMockMvc
class RobustnessTest extends TestDatabase {

    @Autowired
    LoanService loans;

    @Autowired
    LoanRepository loanRows;

    @Autowired
    PaymentService payments;

    @Autowired
    MockMvcTester api;

    @Autowired
    JdbcTemplate db;

    @Autowired
    TransactionTemplate transaction;

    private long newLoan() {
        return loans.create(new NewLoan(1_000_000, 3, new BigDecimal("2.6"), LocalDate.of(2027, 1, 10))).id();
    }

    /**
     * Used to crash with a database error (a 500) for the slower request: each request only locks
     * its own loan, so both passed the key check and the unique index stopped the second insert.
     */
    @Test
    void sameKeyOnTwoLoansAtTheSameMomentPaysOnceAndRefusesTheOther() throws Exception {
        for (int round = 0; round < 5; round++) {
            long first = newLoan();
            long second = newLoan();
            String key = UUID.randomUUID().toString();
            ExecutorService pool = Executors.newFixedThreadPool(2);
            CountDownLatch start = new CountDownLatch(1);
            List<Future<String>> outcomes = new ArrayList<>();
            for (long loan : new long[] {first, second}) {
                outcomes.add(pool.submit(() -> {
                    start.await();
                    try {
                        payments.pay(loan, 10_000, key);
                        return "paid";
                    } catch (IdempotencyConflict e) {
                        return "conflict";
                    }
                }));
            }
            start.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> f : outcomes) {
                results.add(f.get()); // any other exception fails the test here
            }
            pool.shutdown();

            assertThat(results).containsExactlyInAnyOrder("paid", "conflict");
            assertThat(db.queryForObject("SELECT count(*) FROM payments WHERE idempotency_key = ?",
                    Integer.class, key)).isEqualTo(1);
        }
    }

    /** A payment that waits more than 5 seconds for a busy loan gives up with a 503 instead of hanging. */
    @Test
    void paymentGivesUpOnALoanThatStaysLocked() throws Exception {
        long loanId = newLoan();
        CountDownLatch locked = new CountDownLatch(1);
        ExecutorService holder = Executors.newSingleThreadExecutor();
        Future<?> holding = holder.submit(() -> transaction.executeWithoutResult(status -> {
            loanRows.findByIdForUpdate(loanId);
            locked.countDown();
            sleep(Duration.ofSeconds(8));
        }));
        locked.await();

        long started = System.nanoTime();
        MvcTestResult result = api.post().uri("/loans/{id}/payments", loanId)
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 10000}").exchange();
        Duration waited = Duration.ofNanos(System.nanoTime() - started);

        assertThat(result).hasStatus(503);
        assertThat(result).bodyJson().extractingPath("$.retryable").isEqualTo(true);
        assertThat(waited).isBetween(Duration.ofSeconds(4), Duration.ofSeconds(7));
        holding.get();
        holder.shutdown();
        assertThat(db.queryForObject("SELECT count(*) FROM payments WHERE loan_id = ?", Integer.class, loanId))
                .isZero();
    }

    private static void sleep(Duration d) {
        try {
            Thread.sleep(d);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
