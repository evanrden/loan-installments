package io.github.evanrden.loans.payment;

/** A payment, and whether it was just made or found from an earlier request with the same key. */
public record PaymentResult(PaymentView payment, boolean replayed) {
}
