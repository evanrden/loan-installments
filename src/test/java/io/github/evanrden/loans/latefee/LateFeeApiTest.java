package io.github.evanrden.loans.latefee;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.evanrden.loans.TestDatabase;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

/**
 * Late fees through the API, with the clock set by the test. The settings are the defaults in
 * application.properties: 0.1% a day of what is unpaid on a month, at most 10% of that month.
 */
@SpringBootTest
@AutoConfigureMockMvc
class LateFeeApiTest extends TestDatabase {

    // Months of 359.333 / 359.333 / 359.334, due 10 Feb, 10 Mar and 10 Apr 2027.
    private static final LocalDate FIRST_DUE = LocalDate.of(2027, 2, 10);

    @Autowired
    MockMvcTester api;

    @Autowired
    JdbcTemplate db;

    private long loanId;

    @BeforeEach
    void loanTakenOutOnTenJanuary() throws Exception {
        CLOCK.setToday(LocalDate.of(2027, 1, 10));
        MvcTestResult created = api.post().uri("/loans").contentType(MediaType.APPLICATION_JSON).content("""
                {"principal": 1000000, "tenorMonths": 3, "monthlyRatePercent": 2.6, "startDate": "2027-01-10"}
                """).exchange();
        loanId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private MvcTestResult loan() {
        return api.get().uri("/loans/{id}", loanId).exchange();
    }

    private MvcTestResult pay(long amount) {
        return api.post().uri("/loans/{id}/payments", loanId).header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": " + amount + "}").exchange();
    }

    @Test
    void noFeeOnTheDueDate() {
        CLOCK.setToday(FIRST_DUE);

        assertThat(loan()).bodyJson().extractingPath("$.lateFees").isEqualTo(0);
        assertThat(loan()).bodyJson().extractingPath("$.installments[0].status").isEqualTo("UNPAID");
    }

    @Test
    void thirtyDaysLateShowsTheFeeAndOverdue() {
        CLOCK.setToday(FIRST_DUE.plusDays(30));

        // 359.333 x 0.1% x 30 days = 10.779 (rounded down)
        assertThat(loan()).bodyJson().extractingPath("$.installments[0].lateFee").isEqualTo(10_779);
        assertThat(loan()).bodyJson().extractingPath("$.installments[0].status").isEqualTo("OVERDUE");
        assertThat(loan()).bodyJson().extractingPath("$.installments[0].remaining").isEqualTo(359_333 + 10_779);
        // 12 March is also 2 days past month 2's due date (10 March): 359.333 x 0.1% x 2 = 718.
        assertThat(loan()).bodyJson().extractingPath("$.installments[1].lateFee").isEqualTo(718);
        assertThat(loan()).bodyJson().extractingPath("$.installments[2].lateFee").isEqualTo(0);
        assertThat(loan()).bodyJson().extractingPath("$.outstanding").isEqualTo(1_078_000 + 10_779 + 718);
    }

    @Test
    void readingALoanDoesNotSaveTheFee() {
        CLOCK.setToday(FIRST_DUE.plusDays(30));
        loan();

        Long saved = db.queryForObject("SELECT sum(late_fee_charged) FROM installments WHERE loan_id = ?",
                Long.class, loanId);
        assertThat(saved).isZero();
    }

    @Test
    void paymentPaysTheLateFeeFirst() {
        CLOCK.setToday(FIRST_DUE.plusDays(30));

        MvcTestResult result = pay(20_000);

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.allocations[0].lateFee").isEqualTo(10_779);
        assertThat(result).bodyJson().extractingPath("$.allocations[0].interest").isEqualTo(9_221);
        assertThat(result).bodyJson().extractingPath("$.allocations[0].principal").isEqualTo(0);
    }

    @Test
    void partPaymentShrinksTheFeeFromThenOn() {
        // 10 days late: fee 359.333 x 0.1% x 10 = 3.593. Pay 203.593: fee, then 200.000 of the month.
        CLOCK.setToday(FIRST_DUE.plusDays(10));
        pay(203_593);

        // 10 more days on the 159.333 still unpaid: 159.333 x 0.1% x 10 = 1.593.
        CLOCK.setToday(FIRST_DUE.plusDays(20));
        assertThat(loan()).bodyJson().extractingPath("$.installments[0].lateFee").isEqualTo(3_593 + 1_593);
        assertThat(loan()).bodyJson().extractingPath("$.installments[0].remaining").isEqualTo(159_333 + 1_593);
    }

    @Test
    void feeStopsAtTheCap() {
        CLOCK.setToday(FIRST_DUE.plusDays(400));

        // Cap is 10% of 359.333 = 35.933, however late.
        assertThat(loan()).bodyJson().extractingPath("$.installments[0].lateFee").isEqualTo(35_933);
    }

    @Test
    void paidOnTimeMeansNoFeeLater() {
        CLOCK.setToday(FIRST_DUE);
        pay(359_333);

        CLOCK.setToday(FIRST_DUE.plusDays(25));
        assertThat(loan()).bodyJson().extractingPath("$.installments[0].lateFee").isEqualTo(0);
        assertThat(loan()).bodyJson().extractingPath("$.installments[0].status").isEqualTo("PAID");
        // Month 2 is not due until 10 March, so nothing is overdue yet.
        assertThat(loan()).bodyJson().extractingPath("$.lateFees").isEqualTo(0);
    }

    @Test
    void payingEverythingIncludingFeesClearsTheLoan() throws Exception {
        CLOCK.setToday(FIRST_DUE.plusDays(30));
        long outstanding = ((Number) JsonPath.read(loan().getResponse().getContentAsString(), "$.outstanding"))
                .longValue();

        assertThat(pay(outstanding)).hasStatus(201);
        assertThat(loan()).bodyJson().extractingPath("$.outstanding").isEqualTo(0);
        assertThat(pay(1)).hasStatus(422);
    }

    @Test
    void cannotPayMoreThanTheInstallmentsPlusFees() {
        CLOCK.setToday(FIRST_DUE.plusDays(30));

        // Owed: all three months, 10.779 late on month 1 and 718 on month 2.
        assertThat(pay(1_078_000 + 10_779 + 718 + 1)).hasStatus(422);
        assertThat(pay(1_078_000 + 10_779 + 718)).hasStatus(201);
    }
}
