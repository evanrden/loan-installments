package io.github.evanrden.loans.loan;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * What the API sends back. Kept separate from the entity so the JSON shape doesn't change
 * whenever a database column does (the same idea as a Laravel API Resource).
 */
public record LoanView(long id, long principal, int tenorMonths, BigDecimal monthlyRatePercent,
                       LocalDate startDate, long totalToRepay, long outstanding,
                       List<InstallmentView> installments) {

    public record InstallmentView(int number, LocalDate dueDate, long principalDue, long interestDue,
                                  long totalDue, long paid, long remaining, String status) {

        static InstallmentView of(Installment i) {
            long due = i.getPrincipalDue() + i.getInterestDue();
            long paid = due - i.remaining();
            String status = i.remaining() == 0 ? "PAID" : paid > 0 ? "PARTLY_PAID" : "UNPAID";
            return new InstallmentView(i.getNumber(), i.getDueDate(), i.getPrincipalDue(),
                    i.getInterestDue(), due, paid, i.remaining(), status);
        }
    }

    static LoanView of(Loan loan) {
        List<InstallmentView> rows = loan.getInstallments().stream().map(InstallmentView::of).toList();
        return new LoanView(loan.getId(), loan.getPrincipal(), loan.getTenorMonths(),
                loan.getMonthlyRatePercent(), loan.getStartDate(),
                rows.stream().mapToLong(InstallmentView::totalDue).sum(),
                rows.stream().mapToLong(InstallmentView::remaining).sum(),
                rows);
    }
}
