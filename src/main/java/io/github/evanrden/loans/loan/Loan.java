package io.github.evanrden.loans.loan;

import io.github.evanrden.loans.schedule.PlannedInstallment;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "loans")
public class Loan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long principal;

    @Column(name = "tenor_months", nullable = false)
    private int tenorMonths;

    @Column(name = "monthly_rate_percent", nullable = false)
    private BigDecimal monthlyRatePercent;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @OneToMany(mappedBy = "loan", cascade = CascadeType.ALL)
    @OrderBy("number")
    private List<Installment> installments = new ArrayList<>();

    protected Loan() {
        // for JPA
    }

    public Loan(long principal, int tenorMonths, BigDecimal monthlyRatePercent, LocalDate startDate,
                List<PlannedInstallment> schedule) {
        this.principal = principal;
        this.tenorMonths = tenorMonths;
        this.monthlyRatePercent = monthlyRatePercent;
        this.startDate = startDate;
        for (PlannedInstallment planned : schedule) {
            installments.add(new Installment(this, planned));
        }
    }

    public Long getId() {
        return id;
    }

    public long getPrincipal() {
        return principal;
    }

    public int getTenorMonths() {
        return tenorMonths;
    }

    public BigDecimal getMonthlyRatePercent() {
        return monthlyRatePercent;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public List<Installment> getInstallments() {
        return installments;
    }
}
