package io.github.evanrden.loans.payment;

import io.github.evanrden.loans.latefee.LateFeePolicy;
import io.github.evanrden.loans.loan.Installment;
import io.github.evanrden.loans.loan.Loan;
import io.github.evanrden.loans.loan.LoanNotFound;
import io.github.evanrden.loans.loan.LoanRepository;
import io.github.evanrden.loans.payment.PaymentAllocator.Allocation;
import io.github.evanrden.loans.payment.PaymentAllocator.Owed;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private final LoanRepository loans;
    private final PaymentRepository payments;
    private final LateFeePolicy lateFees;
    private final Clock clock;

    public PaymentService(LoanRepository loans, PaymentRepository payments, LateFeePolicy lateFees, Clock clock) {
        this.loans = loans;
        this.payments = payments;
        this.lateFees = lateFees;
        this.clock = clock;
    }

    /**
     * Takes a payment, at most once per idempotency key. Counting late fees, splitting the payment,
     * updating the installments and saving the payment happen in one transaction, so a failure
     * halfway leaves nothing half done.
     */
    @Transactional
    public PaymentResult pay(long loanId, long amount, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > 100) {
            throw new IllegalArgumentException("Idempotency-Key must be 1 to 100 characters");
        }

        // Locks the loan row first: see LoanRepository.findByIdForUpdate. A retry of the same
        // payment waits here until the first attempt has committed, so the check below sees it.
        Loan loan = loans.findByIdForUpdate(loanId).orElseThrow(() -> new LoanNotFound(loanId));

        Optional<Payment> earlier = payments.findByIdempotencyKey(idempotencyKey);
        if (earlier.isPresent()) {
            Payment p = earlier.get();
            if (p.getLoan().getId() != loanId || p.getAmount() != amount) {
                throw new IdempotencyConflict(idempotencyKey);
            }
            return new PaymentResult(PaymentView.of(p), true);
        }

        // Bring late fees up to today before anything is paid, while the amounts are still the old ones.
        LocalDate today = LocalDate.now(clock);
        loan.getInstallments().forEach(i -> i.countLateFee(today, lateFees));

        List<Owed> owed = loan.getInstallments().stream()
                .filter(i -> i.remaining() > 0 || i.lateFeeLeft() > 0)
                .map(i -> new Owed(i.getNumber(), i.lateFeeLeft(), i.interestLeft(), i.principalLeft()))
                .toList();
        List<Allocation> split = PaymentAllocator.allocate(amount, owed);

        Map<Integer, Installment> byNumber = loan.getInstallments().stream()
                .collect(Collectors.toMap(Installment::getNumber, Function.identity()));
        // PostgreSQL keeps microseconds; trimming here makes the POST reply match later GETs.
        Payment payment = new Payment(loan, amount, clock.instant().truncatedTo(ChronoUnit.MICROS), idempotencyKey);
        for (Allocation part : split) {
            Installment installment = byNumber.get(part.number());
            installment.pay(part.lateFee(), part.interest(), part.principal());
            payment.addAllocation(installment, part.lateFee(), part.interest(), part.principal());
        }
        try {
            return new PaymentResult(PaymentView.of(payments.saveAndFlush(payment)), false);
        } catch (DataIntegrityViolationException e) {
            // The lock above only covers this loan. If the same key arrives for a different loan at
            // the same moment, both pass the check and the unique index stops the second insert.
            // That is the same client mistake as a reused key, so it gets the same 409.
            if (String.valueOf(e.getMostSpecificCause().getMessage()).contains("payments_idempotency_key_unique")) {
                throw new IdempotencyConflict(idempotencyKey);
            }
            throw e;
        }
    }

    @Transactional(readOnly = true)
    public List<PaymentView> list(long loanId) {
        if (!loans.existsById(loanId)) {
            throw new LoanNotFound(loanId);
        }
        return payments.findByLoanIdOrderById(loanId).stream().map(PaymentView::of).toList();
    }
}
