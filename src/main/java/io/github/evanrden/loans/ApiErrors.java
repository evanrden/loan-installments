package io.github.evanrden.loans;

import io.github.evanrden.loans.loan.LoanNotFound;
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

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException e) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
    }
}
