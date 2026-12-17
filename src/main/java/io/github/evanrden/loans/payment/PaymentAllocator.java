package io.github.evanrden.loans.payment;

import java.util.ArrayList;
import java.util.List;

/**
 * Decides where a payment goes. The oldest unpaid installment is paid first, and inside each
 * installment the order is late fee, then interest, then principal. That is the usual order for
 * consumer loans: charges are settled before the loan itself shrinks, and the borrower can't skip
 * an old month by paying a newer one.
 */
public final class PaymentAllocator {

    private PaymentAllocator() {
    }

    /** What is still owed on one installment, oldest first. */
    public record Owed(int number, long lateFee, long interest, long principal) {

        long total() {
            return lateFee + interest + principal;
        }
    }

    /** How much of the payment went to one installment. */
    public record Allocation(int number, long lateFee, long interest, long principal) {

        public long total() {
            return lateFee + interest + principal;
        }
    }

    public static List<Allocation> allocate(long amount, List<Owed> owed) {
        if (amount <= 0) {
            throw new IllegalArgumentException("payment must be more than 0");
        }
        long outstanding = owed.stream().mapToLong(Owed::total).sum();
        if (amount > outstanding) {
            throw new Overpayment(amount, outstanding);
        }

        List<Allocation> result = new ArrayList<>();
        long left = amount;
        for (Owed o : owed) {
            if (left == 0) {
                break;
            }
            long toLateFee = Math.min(left, o.lateFee());
            left -= toLateFee;
            long toInterest = Math.min(left, o.interest());
            left -= toInterest;
            long toPrincipal = Math.min(left, o.principal());
            left -= toPrincipal;
            if (toLateFee + toInterest + toPrincipal > 0) {
                result.add(new Allocation(o.number(), toLateFee, toInterest, toPrincipal));
            }
        }
        return result;
    }

    /** Paying more than is owed is refused rather than kept as credit. */
    public static class Overpayment extends RuntimeException {

        public Overpayment(long amount, long outstanding) {
            super("Payment of " + amount + " is more than the " + outstanding + " still owed");
        }
    }
}
