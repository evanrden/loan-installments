package io.github.evanrden.loans.payment;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.evanrden.loans.TestDatabase;
import io.github.evanrden.loans.loan.LoanService;
import io.github.evanrden.loans.loan.NewLoan;
import jakarta.persistence.EntityManagerFactory;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Listing payments must not run one extra query per payment (it took 13 for 10 payments). */
@SpringBootTest(properties = "spring.jpa.properties.hibernate.generate_statistics=true")
class QueryCountTest extends TestDatabase {

    @Autowired
    LoanService loans;

    @Autowired
    PaymentService payments;

    @Autowired
    EntityManagerFactory entityManagerFactory;

    @Test
    void listingPaymentsTakesTheSameFewQueriesHoweverManyThereAre() {
        long loanId = loans.create(new NewLoan(1_000_000, 3, new BigDecimal("2.6"), LocalDate.of(2027, 1, 10))).id();
        Statistics stats = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();

        long withOne = queriesToList(loanId, 1, stats);
        long withTwenty = queriesToList(loanId, 19, stats); // 1 + 19 = 20 payments

        assertThat(withTwenty).isEqualTo(withOne).isLessThanOrEqualTo(3);
    }

    private long queriesToList(long loanId, int morePayments, Statistics stats) {
        for (int i = 0; i < morePayments; i++) {
            payments.pay(loanId, 10_000, UUID.randomUUID().toString());
        }
        stats.clear();
        assertThat(payments.list(loanId)).isNotEmpty();
        return stats.getPrepareStatementCount();
    }
}
