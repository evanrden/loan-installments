package io.github.evanrden.loans.payment;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    // Spring builds the query from the method name: WHERE loan_id = ? ORDER BY id.
    List<Payment> findByLoanIdOrderById(long loanId);
}
