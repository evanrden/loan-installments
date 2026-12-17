package io.github.evanrden.loans.payment;

import static org.assertj.core.api.Assertions.assertThat;

import com.jayway.jsonpath.JsonPath;
import io.github.evanrden.loans.TestDatabase;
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

@SpringBootTest
@AutoConfigureMockMvc
class PaymentApiTest extends TestDatabase {

    @Autowired
    MockMvcTester api;

    @Autowired
    JdbcTemplate db;

    private long loanId;

    @BeforeEach
    void freshLoan() throws Exception {
        // Rp 1.000.000, 3 months, 2.6%: months of 359.333, 359.333 and 359.334.
        MvcTestResult created = api.post().uri("/loans").contentType(MediaType.APPLICATION_JSON).content("""
                {"principal": 1000000, "tenorMonths": 3, "monthlyRatePercent": 2.6, "startDate": "2027-01-10"}
                """).exchange();
        loanId = ((Number) JsonPath.read(created.getResponse().getContentAsString(), "$.id")).longValue();
    }

    private MvcTestResult pay(long amount) {
        return api.post().uri("/loans/{id}/payments", loanId).header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": " + amount + "}").exchange();
    }

    private MvcTestResult loan() {
        return api.get().uri("/loans/{id}", loanId).exchange();
    }

    @Test
    void paymentShowsWhereTheMoneyWent() {
        MvcTestResult result = pay(400_000);

        assertThat(result).hasStatus(201);
        assertThat(result).bodyJson().extractingPath("$.amount").isEqualTo(400_000);
        assertThat(result).bodyJson().extractingPath("$.allocations[0].installment").isEqualTo(1);
        assertThat(result).bodyJson().extractingPath("$.allocations[0].interest").isEqualTo(26_000);
        assertThat(result).bodyJson().extractingPath("$.allocations[0].principal").isEqualTo(333_333);
        assertThat(result).bodyJson().extractingPath("$.allocations[1].installment").isEqualTo(2);
        assertThat(result).bodyJson().extractingPath("$.allocations[1].interest").isEqualTo(26_000);
        assertThat(result).bodyJson().extractingPath("$.allocations[1].principal").isEqualTo(14_667);
    }

    @Test
    void loanReflectsThePayment() {
        pay(400_000);

        MvcTestResult after = loan();
        assertThat(after).bodyJson().extractingPath("$.outstanding").isEqualTo(678_000);
        assertThat(after).bodyJson().extractingPath("$.installments[*].status")
                .asArray().containsExactly("PAID", "PARTLY_PAID", "UNPAID");
        assertThat(after).bodyJson().extractingPath("$.installments[1].remaining").isEqualTo(318_666);
    }

    @Test
    void severalPaymentsClearTheLoan() {
        assertThat(pay(359_333)).hasStatus(201);
        assertThat(pay(359_333)).hasStatus(201);
        assertThat(pay(359_334)).hasStatus(201);

        assertThat(loan()).bodyJson().extractingPath("$.outstanding").isEqualTo(0);
        assertThat(loan()).bodyJson().extractingPath("$.installments[*].status")
                .asArray().containsOnly("PAID");
        assertThat(api.get().uri("/loans/{id}/payments", loanId).exchange())
                .bodyJson().extractingPath("$[*].amount").asArray().containsExactly(359_333, 359_333, 359_334);
    }

    @Test
    void overpaymentIsRefusedAndChangesNothing() {
        MvcTestResult result = pay(1_078_001);

        assertThat(result).hasStatus(422);
        assertThat(loan()).bodyJson().extractingPath("$.outstanding").isEqualTo(1_078_000);
        assertThat(db.queryForObject("SELECT count(*) FROM payments WHERE loan_id = ?", Integer.class, loanId))
                .isZero();
    }

    @Test
    void paidOffLoanTakesNoMoreMoney() {
        pay(1_078_000);

        assertThat(pay(1)).hasStatus(422);
    }

    @Test
    void savedAllocationsMatchTheInstallments() {
        pay(500_000);
        pay(200_000);

        // In the database, what the allocations say was paid must equal what the installments say.
        Long allocated = db.queryForObject("""
                SELECT coalesce(sum(a.interest + a.principal), 0)
                FROM payment_allocations a JOIN payments p ON p.id = a.payment_id
                WHERE p.loan_id = ?""", Long.class, loanId);
        Long paidOnInstallments = db.queryForObject(
                "SELECT sum(interest_paid + principal_paid) FROM installments WHERE loan_id = ?", Long.class, loanId);
        assertThat(allocated).isEqualTo(700_000L).isEqualTo(paidOnInstallments);
    }

    @Test
    void amountMustBeAWholeNumberOfRupiah() {
        // Used to be accepted as 1.000 with the .9 silently dropped.
        MvcTestResult decimal = api.post().uri("/loans/{id}/payments", loanId).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": 1000.9}").exchange();
        MvcTestResult text = api.post().uri("/loans/{id}/payments", loanId).header("Idempotency-Key", UUID.randomUUID().toString())
                .contentType(MediaType.APPLICATION_JSON).content("{\"amount\": \"5000\"}").exchange();

        assertThat(decimal).hasStatus(400);
        assertThat(text).hasStatus(400);
        assertThat(db.queryForObject("SELECT count(*) FROM payments WHERE loan_id = ?", Integer.class, loanId))
                .isZero();
    }

    @Test
    void paymentTimeIsTheSameInTheReplyAndInTheList() throws Exception {
        MvcTestResult reply = pay(10_000);
        MvcTestResult list = api.get().uri("/loans/{id}/payments", loanId).exchange();

        String paidAt = JsonPath.read(reply.getResponse().getContentAsString(), "$.paidAt");
        assertThat(list).bodyJson().extractingPath("$[0].paidAt").isEqualTo(paidAt);
    }

    @Test
    void zeroOrNegativeAmountIs400() {
        assertThat(pay(0)).hasStatus(400);
        assertThat(pay(-100)).hasStatus(400);
    }

    @Test
    void paymentToAnUnknownLoanIs404() {
        MvcTestResult result = api.post().uri("/loans/999999/payments").header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\": 1000}").exchange();

        assertThat(result).hasStatus(404);
        assertThat(api.get().uri("/loans/999999/payments").exchange()).hasStatus(404);
    }
}
