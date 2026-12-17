package io.github.evanrden.loans.payment;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    // Spring builds the query from the method name: WHERE loan_id = ? ORDER BY id.
    // The entity graph loads each payment's allocations and their installments in the same query;
    // without it, listing 10 payments took 13 SQL statements (one extra per payment).
    @EntityGraph(attributePaths = {"loan", "allocations", "allocations.installment"})
    List<Payment> findByLoanIdOrderById(long loanId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
}
