package io.github.evanrden.loans.payment;

import io.github.evanrden.loans.loan.Installment;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/** The part of one payment that went to one installment. */
@Entity
@Table(name = "payment_allocations")
public class PaymentAllocation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "payment_id")
    private Payment payment;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "installment_id")
    private Installment installment;

    @Column(name = "late_fee", nullable = false)
    private long lateFee;

    @Column(nullable = false)
    private long interest;

    @Column(nullable = false)
    private long principal;

    protected PaymentAllocation() {
        // for JPA
    }

    PaymentAllocation(Payment payment, Installment installment, long lateFee, long interest, long principal) {
        this.lateFee = lateFee;
        this.payment = payment;
        this.installment = installment;
        this.interest = interest;
        this.principal = principal;
    }

    public Installment getInstallment() {
        return installment;
    }

    public long getLateFee() {
        return lateFee;
    }

    public long getInterest() {
        return interest;
    }

    public long getPrincipal() {
        return principal;
    }
}
