package io.github.evanrden.loans.loan;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface LoanRepository extends JpaRepository<Loan, Long> {

    /**
     * Loads a loan with SELECT ... FOR UPDATE. Until this transaction ends, any other payment
     * for the same loan waits here, so two payments can't both start from the same "paid so far"
     * and overwrite each other. Payments to different loans don't wait for each other.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT l FROM Loan l WHERE l.id = :id")
    Optional<Loan> findByIdForUpdate(long id);
}
