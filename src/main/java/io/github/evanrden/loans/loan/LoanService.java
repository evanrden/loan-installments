package io.github.evanrden.loans.loan;

import io.github.evanrden.loans.latefee.LateFeePolicy;
import io.github.evanrden.loans.schedule.ScheduleCalculator;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoanService {

    private final LoanRepository loans;
    private final LateFeePolicy lateFees;
    private final Clock clock;

    public LoanService(LoanRepository loans, LateFeePolicy lateFees, Clock clock) {
        this.loans = loans;
        this.lateFees = lateFees;
        this.clock = clock;
    }

    /** Saves the loan and its whole schedule in one transaction: all rows or none. */
    @Transactional
    public LoanView create(NewLoan request) {
        LocalDate today = LocalDate.now(clock);
        if (request.startDate().isBefore(today)) {
            // A back-dated loan would be born overdue, with late fees nobody ever had a chance to avoid.
            throw new IllegalArgumentException("startDate cannot be before today (" + today + ")");
        }
        var schedule = ScheduleCalculator.plan(request.principal(), request.tenorMonths(),
                request.monthlyRatePercent(), request.startDate());
        Loan loan = new Loan(request.principal(), request.tenorMonths(), request.monthlyRatePercent(),
                request.startDate(), schedule);
        return LoanView.of(loans.save(loan), today, lateFees);
    }

    @Transactional(readOnly = true)
    public LoanView get(long id) {
        LocalDate today = LocalDate.now(clock);
        return loans.findById(id)
                .map(loan -> LoanView.of(loan, today, lateFees))
                .orElseThrow(() -> new LoanNotFound(id));
    }
}
