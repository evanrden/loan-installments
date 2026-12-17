package io.github.evanrden.loans.loan;

import io.github.evanrden.loans.latefee.LateFeePolicy;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * What the API sends back. Kept separate from the entity so the JSON shape doesn't change
 * whenever a database column does (the same idea as a Laravel API Resource).
 *
 * Late fees are shown as of {@code asOf}: what was already counted plus what has built up since.
 * Reading a loan never changes it; the new days are only saved when a payment comes in.
 */
public record LoanView(long id, long principal, int tenorMonths, BigDecimal monthlyRatePercent,
                       LocalDate startDate, LocalDate asOf, long totalToRepay, long lateFees,
                       long outstanding, List<InstallmentView> installments) {

    public record InstallmentView(int number, LocalDate dueDate, long principalDue, long interestDue,
                                  long totalDue, long lateFee, long paid, long remaining, String status) {

        static InstallmentView of(Installment i, LocalDate today, LateFeePolicy policy) {
            long lateFee = i.getLateFeeCharged() + i.lateFeeSinceLastCount(today, policy);
            long paid = i.getTotalDue() - i.remaining() + i.getLateFeePaid();
            long remaining = i.remaining() + lateFee - i.getLateFeePaid();
            String status;
            if (remaining == 0) {
                status = "PAID";
            } else if (today.isAfter(i.getDueDate())) {
                status = "OVERDUE";
            } else if (paid > 0) {
                status = "PARTLY_PAID";
            } else {
                status = "UNPAID";
            }
            return new InstallmentView(i.getNumber(), i.getDueDate(), i.getPrincipalDue(), i.getInterestDue(),
                    i.getTotalDue(), lateFee, paid, remaining, status);
        }
    }

    static LoanView of(Loan loan, LocalDate today, LateFeePolicy policy) {
        List<InstallmentView> rows = loan.getInstallments().stream()
                .map(i -> InstallmentView.of(i, today, policy))
                .toList();
        return new LoanView(loan.getId(), loan.getPrincipal(), loan.getTenorMonths(),
                loan.getMonthlyRatePercent(), loan.getStartDate(), today,
                rows.stream().mapToLong(InstallmentView::totalDue).sum(),
                rows.stream().mapToLong(InstallmentView::lateFee).sum(),
                rows.stream().mapToLong(InstallmentView::remaining).sum(),
                rows);
    }
}
