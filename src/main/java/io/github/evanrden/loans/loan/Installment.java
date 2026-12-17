package io.github.evanrden.loans.loan;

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

    protected Installment() {
        // for JPA
    }

    Installment(Loan loan, PlannedInstallment planned) {
        this.loan = loan;
        this.number = planned.number();
        this.dueDate = planned.dueDate();
        this.principalDue = planned.principalDue();
        this.interestDue = planned.interestDue();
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

    public long remaining() {
        return principalDue - principalPaid + interestDue - interestPaid;
    }
}
