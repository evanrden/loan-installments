package io.github.evanrden.loans.schedule;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ScheduleCalculatorTest {

    private static final LocalDate START = LocalDate.of(2027, 1, 10);

    @Test
    void evenLoanSplitsIntoEqualMonths() {
        // Rp 1.200.000 over 3 months at 2% a month: interest 24.000 a month.
        List<PlannedInstallment> plan = ScheduleCalculator.plan(1_200_000, 3, new BigDecimal("2"), START);

        assertThat(plan).extracting(PlannedInstallment::principalDue).containsExactly(400_000L, 400_000L, 400_000L);
        assertThat(plan).extracting(PlannedInstallment::interestDue).containsExactly(24_000L, 24_000L, 24_000L);
        assertThat(plan).extracting(PlannedInstallment::totalDue).containsOnly(424_000L);
    }

    @Test
    void lastMonthTakesTheRoundingLeftover() {
        // Rp 1.000.000 over 3 months does not divide evenly: 333.333 + 333.333 + 333.334.
        List<PlannedInstallment> plan = ScheduleCalculator.plan(1_000_000, 3, new BigDecimal("2.6"), START);

        assertThat(plan).extracting(PlannedInstallment::principalDue).containsExactly(333_333L, 333_333L, 333_334L);
        // Total interest 1.000.000 x 2.6% x 3 = 78.000, which does divide: 26.000 each.
        assertThat(plan).extracting(PlannedInstallment::interestDue).containsOnly(26_000L);
    }

    @Test
    void installmentsAlwaysAddUpToTheLoanTotal() {
        for (long principal : new long[] {999_999, 1_234_567, 7_000_001}) {
            for (int tenor = 1; tenor <= 24; tenor++) {
                List<PlannedInstallment> plan =
                        ScheduleCalculator.plan(principal, tenor, new BigDecimal("2.99"), START);

                long totalInterest = new BigDecimal(principal).multiply(new BigDecimal("2.99"))
                        .multiply(BigDecimal.valueOf(tenor)).divide(BigDecimal.valueOf(100), 0,
                                java.math.RoundingMode.HALF_UP).longValueExact();

                assertThat(plan).hasSize(tenor);
                assertThat(plan.stream().mapToLong(PlannedInstallment::principalDue).sum()).isEqualTo(principal);
                assertThat(plan.stream().mapToLong(PlannedInstallment::interestDue).sum()).isEqualTo(totalInterest);
            }
        }
    }

    @Test
    void zeroInterestLoanHasNoInterest() {
        List<PlannedInstallment> plan = ScheduleCalculator.plan(600_000, 6, BigDecimal.ZERO, START);

        assertThat(plan).extracting(PlannedInstallment::interestDue).containsOnly(0L);
        assertThat(plan).extracting(PlannedInstallment::principalDue).containsOnly(100_000L);
    }

    @Test
    void dueDatesFallOnTheSameDayEachMonth() {
        List<PlannedInstallment> plan = ScheduleCalculator.plan(300_000, 3, BigDecimal.ONE, START);

        assertThat(plan).extracting(PlannedInstallment::dueDate).containsExactly(
                LocalDate.of(2027, 2, 10), LocalDate.of(2027, 3, 10), LocalDate.of(2027, 4, 10));
    }

    @Test
    void loanStartedOnTheThirtyFirstPaysOnTheLastDayOfShortMonths() {
        List<PlannedInstallment> plan =
                ScheduleCalculator.plan(300_000, 3, BigDecimal.ONE, LocalDate.of(2027, 1, 31));

        assertThat(plan).extracting(PlannedInstallment::dueDate).containsExactly(
                LocalDate.of(2027, 2, 28), LocalDate.of(2027, 3, 31), LocalDate.of(2027, 4, 30));
    }

    @Test
    void rejectsLoansThatMakeNoSense() {
        assertThatThrownBy(() -> ScheduleCalculator.plan(0, 3, BigDecimal.ONE, START))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ScheduleCalculator.plan(100_000, 0, BigDecimal.ONE, START))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> ScheduleCalculator.plan(100_000, 3, new BigDecimal("-1"), START))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
