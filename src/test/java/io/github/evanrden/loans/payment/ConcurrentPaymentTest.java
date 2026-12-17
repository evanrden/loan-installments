package io.github.evanrden.loans.payment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.evanrden.loans.TestDatabase;
import io.github.evanrden.loans.loan.LoanService;
import io.github.evanrden.loans.loan.NewLoan;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Many payments for the same loan arriving at the same moment. Before the loan row was locked,
 * 8 payments of 10.000 were all recorded (80.000) but only 10.000 reached the installments.
 */
@SpringBootTest
class ConcurrentPaymentTest extends TestDatabase {

    @Autowired
    LoanService loans;

    @Autowired
    PaymentService payments;

    @Autowired
    JdbcTemplate db;

    private long newLoan() {
        // Owes 1.078.000 in total.
        return loans.create(new NewLoan(1_000_000, 3, new BigDecimal("2.6"), LocalDate.of(2027, 1, 10))).id();
    }

    /** Runs the same payment from several threads released at the same instant. */
    private List<String> payAtOnce(long loanId, long amount, int times) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(times);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        Callable<String> pay = () -> {
            start.await();
            try {
                payments.pay(loanId, amount, UUID.randomUUID().toString());
                return "paid";
            } catch (PaymentAllocator.Overpayment e) {
                return "refused";
            }
        };
        for (int i = 0; i < times; i++) {
            futures.add(pool.submit(pay));
        }
        start.countDown();
        List<String> outcomes = new ArrayList<>();
        for (Future<String> f : futures) {
            outcomes.add(f.get());
        }
        pool.shutdown();
        return outcomes;
    }

    private long recorded(long loanId) {
        return db.queryForObject("SELECT coalesce(sum(amount), 0) FROM payments WHERE loan_id = ?", Long.class, loanId);
    }

    private long applied(long loanId) {
        return db.queryForObject(
                "SELECT sum(interest_paid + principal_paid) FROM installments WHERE loan_id = ?", Long.class, loanId);
    }

    @Test
    void everySimultaneousPaymentIsCredited() throws Exception {
        long loanId = newLoan();

        List<String> outcomes = payAtOnce(loanId, 10_000, 8);

        assertThat(outcomes).containsOnly("paid");
        assertThat(recorded(loanId)).isEqualTo(80_000);
        assertThat(applied(loanId)).isEqualTo(80_000);
    }

    @Test
    void simultaneousPaymentsCanNeverTakeMoreThanIsOwed() throws Exception {
        long loanId = newLoan();

        // 8 x 200.000 = 1.600.000 offered, only 1.078.000 owed: 5 fit, the rest must be refused.
        List<String> outcomes = payAtOnce(loanId, 200_000, 8);

        assertThat(outcomes).filteredOn("paid"::equals).hasSize(5);
        assertThat(outcomes).filteredOn("refused"::equals).hasSize(3);
        assertThat(recorded(loanId)).isEqualTo(1_000_000).isEqualTo(applied(loanId));
    }
}
