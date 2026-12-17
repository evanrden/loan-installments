package io.github.evanrden.loans.schedule;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Splits a flat-interest loan into monthly installments.
 *
 * Flat interest: every month pays the same interest, worked out on the original principal
 * (this is how most Indonesian consumer credit quotes its "bunga flat"). All amounts are whole
 * rupiah. Dividing rarely comes out even, so every month is rounded down and the last month
 * takes whatever is left. That way the installments always add up to exactly the loan total.
 */
public final class ScheduleCalculator {

    private ScheduleCalculator() {
    }

    public static List<PlannedInstallment> plan(long principal, int tenorMonths,
                                                BigDecimal monthlyRatePercent, LocalDate startDate) {
        if (principal <= 0) {
            throw new IllegalArgumentException("principal must be more than 0");
        }
        if (tenorMonths < 1) {
            throw new IllegalArgumentException("tenor must be at least 1 month");
        }
        if (monthlyRatePercent.signum() < 0) {
            throw new IllegalArgumentException("interest rate cannot be negative");
        }

        // Total interest for the whole loan, rounded once to whole rupiah.
        long totalInterest = BigDecimal.valueOf(principal)
                .multiply(monthlyRatePercent)
                .multiply(BigDecimal.valueOf(tenorMonths))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP)
                .longValueExact();

        long principalEach = principal / tenorMonths;      // integer division rounds down
        long interestEach = totalInterest / tenorMonths;

        List<PlannedInstallment> schedule = new ArrayList<>(tenorMonths);
        for (int n = 1; n <= tenorMonths; n++) {
            boolean last = n == tenorMonths;
            long principalDue = last ? principal - principalEach * (tenorMonths - 1) : principalEach;
            long interestDue = last ? totalInterest - interestEach * (tenorMonths - 1) : interestEach;
            // plusMonths keeps month ends sensible: 31 January + 1 month is 28 (or 29) February.
            schedule.add(new PlannedInstallment(n, startDate.plusMonths(n), principalDue, interestDue));
        }
        return schedule;
    }
}
