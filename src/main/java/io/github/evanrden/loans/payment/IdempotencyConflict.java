package io.github.evanrden.loans.payment;

/** The key was already used for a different payment: the client has a bug, so nothing is paid. */
public class IdempotencyConflict extends RuntimeException {

    public IdempotencyConflict(String key) {
        super("Idempotency-Key '" + key + "' was already used for a different payment");
    }
}
