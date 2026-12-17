package io.github.evanrden.loans.schedule;

import java.time.LocalDate;

/** One month of a schedule before it is saved. Amounts are whole rupiah. */
public record PlannedInstallment(int number, LocalDate dueDate, long principalDue, long interestDue) {

    public long totalDue() {
        return principalDue + interestDue;
    }
}
