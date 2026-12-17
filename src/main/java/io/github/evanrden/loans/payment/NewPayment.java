package io.github.evanrden.loans.payment;

import jakarta.validation.constraints.Positive;

/** The body of POST /loans/{id}/payments. Whole rupiah. */
public record NewPayment(@Positive long amount) {
}
