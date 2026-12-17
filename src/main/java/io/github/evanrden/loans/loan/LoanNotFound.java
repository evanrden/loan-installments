package io.github.evanrden.loans.loan;

public class LoanNotFound extends RuntimeException {

    public LoanNotFound(long id) {
        super("Loan " + id + " does not exist");
    }
}
