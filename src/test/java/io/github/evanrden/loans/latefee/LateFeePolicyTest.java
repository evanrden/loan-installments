package io.github.evanrden.loans.latefee;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class LateFeePolicyTest {

    // 0.1% a day, at most 10% of the installment.
    private final LateFeePolicy policy = new LateFeePolicy(new BigDecimal("0.1"), new BigDecimal("10"));
    private final LocalDate due = LocalDate.of(2027, 2, 10);

    @Test
    void nothingOnOrBeforeTheDueDate() {
        assertThat(policy.feeFor(359_333, 359_333, 0, due, due)).isZero();
        assertThat(policy.feeFor(359_333, 359_333, 0, due, due.minusDays(5))).isZero();
    }

    @Test
    void oneDayLate() {
        // 359.333 x 0.1% = 359,333 -> 359 (rounded down)
        assertThat(policy.feeFor(359_333, 359_333, 0, due, due.plusDays(1))).isEqualTo(359);
    }

    @Test
    void thirtyDaysLate() {
        // 359.333 x 0.1% x 30 = 10.779,99 -> 10.779
        assertThat(policy.feeFor(359_333, 359_333, 0, due, due.plusDays(30))).isEqualTo(10_779);
    }

    @Test
    void feeIsOnWhatIsStillUnpaid() {
        // Only 100.000 of the month is left: 100.000 x 0.1% x 10 = 1.000
        assertThat(policy.feeFor(100_000, 359_333, 0, due, due.plusDays(10))).isEqualTo(1_000);
    }

    @Test
    void stopsAtTheCap() {
        // Cap is 10% of 359.333 = 35.933. A year late would be 131.156 without it.
        assertThat(policy.feeFor(359_333, 359_333, 0, due, due.plusDays(365))).isEqualTo(35_933);
    }

    @Test
    void capCountsWhatWasAlreadyCharged() {
        assertThat(policy.feeFor(359_333, 359_333, 35_000, due, due.plusDays(30))).isEqualTo(933);
        assertThat(policy.feeFor(359_333, 359_333, 35_933, due, due.plusDays(30))).isZero();
    }

    @Test
    void fullyPaidMonthCostsNothing() {
        assertThat(policy.feeFor(0, 359_333, 0, due, due.plusDays(30))).isZero();
    }
}
