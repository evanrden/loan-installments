package io.github.evanrden.loans;

import io.github.evanrden.loans.loan.LoanNotFound;
import io.github.evanrden.loans.payment.IdempotencyConflict;
import io.github.evanrden.loans.payment.PaymentAllocator;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Turns exceptions into JSON error bodies (RFC 9457 "problem details").
 * Bad request bodies are already handled by Spring once spring.mvc.problemdetails.enabled is on.
 */
@RestControllerAdvice
public class ApiErrors {

    @ExceptionHandler(LoanNotFound.class)
    ProblemDetail notFound(LoanNotFound e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, e.getMessage());
    }

    /** 409: the key was already used for a different payment. */
    @ExceptionHandler(IdempotencyConflict.class)
    ProblemDetail conflict(IdempotencyConflict e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.CONFLICT, e.getMessage());
    }

    /** 422: the request is well formed, but paying that much isn't allowed. */
    @ExceptionHandler(PaymentAllocator.Overpayment.class)
    ProblemDetail overpayment(PaymentAllocator.Overpayment e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.UNPROCESSABLE_CONTENT, e.getMessage());
    }

    /**
     * 503: another payment held this loan for more than 5 seconds. Nothing was paid, and because
     * payments carry an idempotency key, the client can safely send the same request again.
     */
    @ExceptionHandler(PessimisticLockingFailureException.class)
    ProblemDetail busy(PessimisticLockingFailureException e) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "This loan is busy with another payment. Nothing was paid; send the same request again.");
        problem.setProperty("retryable", true);
        return problem;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
