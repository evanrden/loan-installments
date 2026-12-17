package io.github.evanrden.loans.loan;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.evanrden.loans.TestDatabase;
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
class LoanApiTest extends TestDatabase {

    @Autowired
    MockMvcTester api;

    @Autowired
    JdbcTemplate db;

    private MvcTestResult createLoan(String json) {
        return api.post().uri("/loans").contentType(MediaType.APPLICATION_JSON).content(json).exchange();
    }

    @Test
    void createsALoanWithItsSchedule() {
        MvcTestResult result = createLoan("""
                {"principal": 1000000, "tenorMonths": 3, "monthlyRatePercent": 2.6, "startDate": "2027-01-10"}
                """);

        assertThat(result).hasStatus(201);
        assertThat(result.getResponse().getHeader("Location")).matches("/loans/\\d+");
        assertThat(result).bodyJson().extractingPath("$.totalToRepay").isEqualTo(1_078_000);
        assertThat(result).bodyJson().extractingPath("$.outstanding").isEqualTo(1_078_000);
        assertThat(result).bodyJson().extractingPath("$.installments[*].totalDue")
                .asArray().containsExactly(359_333, 359_333, 359_334);
        assertThat(result).bodyJson().extractingPath("$.installments[0].dueDate").isEqualTo("2027-02-10");
    }

    @Test
    void savesEveryInstallmentRow() throws Exception {
        MvcTestResult result = createLoan("""
                {"principal": 1200000, "tenorMonths": 12, "monthlyRatePercent": 1.5, "startDate": "2027-01-10"}
                """);
        long id = ((Number) com.jayway.jsonpath.JsonPath.read(result.getResponse().getContentAsString(), "$.id"))
                .longValue();

        Integer rows = db.queryForObject("SELECT count(*) FROM installments WHERE loan_id = ?", Integer.class, id);
        Long principalSum = db.queryForObject(
                "SELECT sum(principal_due) FROM installments WHERE loan_id = ?", Long.class, id);
        assertThat(rows).isEqualTo(12);
        assertThat(principalSum).isEqualTo(1_200_000L);
    }

    @Test
    void readsALoanBack() {
        MvcTestResult created = createLoan("""
                {"principal": 600000, "tenorMonths": 6, "monthlyRatePercent": 0, "startDate": "2027-03-01"}
                """);
        String location = created.getResponse().getHeader("Location");

        MvcTestResult read = api.get().uri(location).exchange();

        assertThat(read).hasStatusOk();
        assertThat(read).bodyJson().extractingPath("$.principal").isEqualTo(600_000);
        assertThat(read).bodyJson().extractingPath("$.installments").asArray().hasSize(6);
    }

    @Test
    void startDateCannotBeInThePast() {
        // The test clock says today is 1 January 2027. A back-dated loan used to be accepted and was
        // immediately overdue with late fees.
        assertThat(createLoan("""
                {"principal": 1000000, "tenorMonths": 3, "monthlyRatePercent": 2, "startDate": "2026-12-31"}
                """)).hasStatus(400);
        assertThat(createLoan("""
                {"principal": 1000000, "tenorMonths": 3, "monthlyRatePercent": 2, "startDate": "2027-01-01"}
                """)).hasStatus(201);
    }

    @Test
    void unknownLoanIs404() {
        assertThat(api.get().uri("/loans/999999").exchange()).hasStatus(404);
    }

    @Test
    void rejectsLoansOutsideTheLimits() {
        assertThat(createLoan("""
                {"principal": 5000, "tenorMonths": 3, "monthlyRatePercent": 2, "startDate": "2027-01-10"}
                """)).hasStatus(400);
        assertThat(createLoan("""
                {"principal": 1000000, "tenorMonths": 0, "monthlyRatePercent": 2, "startDate": "2027-01-10"}
                """)).hasStatus(400);
        assertThat(createLoan("""
                {"principal": 1000000, "tenorMonths": 3, "monthlyRatePercent": -1, "startDate": "2027-01-10"}
                """)).hasStatus(400);
        assertThat(createLoan("""
                {"principal": 1000000, "tenorMonths": 3, "monthlyRatePercent": 2}
                """)).hasStatus(400);
        // Whole rupiah only: used to be accepted as 1.000.000.
        assertThat(createLoan("""
                {"principal": 1000000.75, "tenorMonths": 3, "monthlyRatePercent": 2, "startDate": "2027-01-10"}
                """)).hasStatus(400);
        assertThat(createLoan("""
                {"principal": 1000000, "tenorMonths": 2.5, "monthlyRatePercent": 2, "startDate": "2027-01-10"}
                """)).hasStatus(400);
    }
}
