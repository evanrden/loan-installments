package io.github.evanrden.loans.loan;

import io.github.evanrden.loans.schedule.ScheduleCalculator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoanService {

    private final LoanRepository loans;

    public LoanService(LoanRepository loans) {
        this.loans = loans;
    }

    /** Saves the loan and its whole schedule in one transaction: all rows or none. */
    @Transactional
    public LoanView create(NewLoan request) {
        var schedule = ScheduleCalculator.plan(request.principal(), request.tenorMonths(),
                request.monthlyRatePercent(), request.startDate());
        Loan loan = new Loan(request.principal(), request.tenorMonths(), request.monthlyRatePercent(),
                request.startDate(), schedule);
        return LoanView.of(loans.save(loan));
    }

    @Transactional(readOnly = true)
    public LoanView get(long id) {
        return loans.findById(id).map(LoanView::of).orElseThrow(() -> new LoanNotFound(id));
    }
}
