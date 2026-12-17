package io.github.evanrden.loans.payment;

import java.time.Instant;
import java.util.List;

public record PaymentView(long id, long loanId, long amount, Instant paidAt, List<Part> allocations) {

    /** "Of this payment, this much paid installment N's late fee, its interest and its principal." */
    public record Part(int installment, long lateFee, long interest, long principal) {
    }

    static PaymentView of(Payment p) {
        List<Part> parts = p.getAllocations().stream()
                .map(a -> new Part(a.getInstallment().getNumber(), a.getLateFee(), a.getInterest(),
                        a.getPrincipal()))
                .toList();
        return new PaymentView(p.getId(), p.getLoan().getId(), p.getAmount(), p.getPaidAt(), parts);
    }
}
