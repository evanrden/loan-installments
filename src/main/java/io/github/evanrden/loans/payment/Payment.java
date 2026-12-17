package io.github.evanrden.loans.payment;

import io.github.evanrden.loans.loan.Installment;
import io.github.evanrden.loans.loan.Loan;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "loan_id")
    private Loan loan;

    @Column(nullable = false)
    private long amount;

    @Column(name = "idempotency_key", nullable = false, updatable = false)
    private String idempotencyKey;

    @Column(name = "paid_at", nullable = false)
    private Instant paidAt;

    @OneToMany(mappedBy = "payment", cascade = CascadeType.ALL)
    @OrderBy("id")
    private List<PaymentAllocation> allocations = new ArrayList<>();

    protected Payment() {
        // for JPA
    }

    Payment(Loan loan, long amount, Instant paidAt, String idempotencyKey) {
        this.idempotencyKey = idempotencyKey;
        this.loan = loan;
        this.amount = amount;
        this.paidAt = paidAt;
    }

    void addAllocation(Installment installment, long lateFee, long interest, long principal) {
        allocations.add(new PaymentAllocation(this, installment, lateFee, interest, principal));
    }

    public Long getId() {
        return id;
    }

    public Loan getLoan() {
        return loan;
    }

    public long getAmount() {
        return amount;
    }

    public Instant getPaidAt() {
        return paidAt;
    }

    public List<PaymentAllocation> getAllocations() {
        return allocations;
    }
}
