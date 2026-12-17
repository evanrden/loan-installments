package io.github.evanrden.loans.loan;

import io.github.evanrden.loans.latefee.LateFeePolicy;
import io.github.evanrden.loans.schedule.PlannedInstallment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;

@Entity
@Table(name = "installments")
public class Installment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "loan_id")
    private Loan loan;

    @Column(nullable = false)
    private int number;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(name = "principal_due", nullable = false)
    private long principalDue;

    @Column(name = "interest_due", nullable = false)
    private long interestDue;

    @Column(name = "principal_paid", nullable = false)
    private long principalPaid;

    @Column(name = "interest_paid", nullable = false)
    private long interestPaid;

    @Column(name = "late_fee_charged", nullable = false)
    private long lateFeeCharged;

    @Column(name = "late_fee_paid", nullable = false)
    private long lateFeePaid;

    /** Late fees have been counted for every day up to and including this one. */
    @Column(name = "late_fee_counted_through", nullable = false)
    private LocalDate lateFeeCountedThrough;

    protected Installment() {
        // for JPA
    }

    Installment(Loan loan, PlannedInstallment planned) {
        this.loan = loan;
        this.number = planned.number();
        this.dueDate = planned.dueDate();
        this.principalDue = planned.principalDue();
        this.interestDue = planned.interestDue();
        this.lateFeeCountedThrough = planned.dueDate();
    }

    /**
     * The late fee not yet counted between the last count and {@code today}. The unpaid amount
     * hasn't changed since the last count (a payment always counts first), so one multiplication
     * covers every day in between.
     */
    public long lateFeeSinceLastCount(LocalDate today, LateFeePolicy policy) {
        return policy.feeFor(remaining(), getTotalDue(), lateFeeCharged, lateFeeCountedThrough, today);
    }

    /** Adds the uncounted late fee. Called before every payment, while the loan is locked. */
    public void countLateFee(LocalDate today, LateFeePolicy policy) {
        if (today.isAfter(lateFeeCountedThrough)) {
            lateFeeCharged += lateFeeSinceLastCount(today, policy);
            lateFeeCountedThrough = today;
        }
    }

    /** Records part of a payment. The amounts were already checked by the allocator. */
    public void pay(long lateFee, long interest, long principal) {
        if (lateFee > lateFeeLeft() || interest > interestLeft() || principal > principalLeft()) {
            throw new IllegalStateException("installment " + number + " would be overpaid");
        }
        lateFeePaid += lateFee;
        interestPaid += interest;
        principalPaid += principal;
    }

    public long lateFeeLeft() {
        return lateFeeCharged - lateFeePaid;
    }

    /** The installment itself, without late fees. */
    public long getTotalDue() {
        return principalDue + interestDue;
    }

    public long getLateFeeCharged() {
        return lateFeeCharged;
    }

    public long getLateFeePaid() {
        return lateFeePaid;
    }

    public Long getId() {
        return id;
    }

    public Loan getLoan() {
        return loan;
    }

    public long interestLeft() {
        return interestDue - interestPaid;
    }

    public long principalLeft() {
        return principalDue - principalPaid;
    }

    public int getNumber() {
        return number;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public long getPrincipalDue() {
        return principalDue;
    }

    public long getInterestDue() {
        return interestDue;
    }

    public long getPrincipalPaid() {
        return principalPaid;
    }

    public long getInterestPaid() {
        return interestPaid;
    }

    /** Principal and interest still unpaid (late fees are separate). */
    public long remaining() {
        return principalLeft() + interestLeft();
    }
}
