package io.github.evanrden.loans.payment;

import io.github.evanrden.loans.loan.Installment;
import io.github.evanrden.loans.loan.Loan;
import io.github.evanrden.loans.loan.LoanNotFound;
import io.github.evanrden.loans.loan.LoanRepository;
import io.github.evanrden.loans.payment.PaymentAllocator.Allocation;
import io.github.evanrden.loans.payment.PaymentAllocator.Owed;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PaymentService {

    private final LoanRepository loans;
    private final PaymentRepository payments;
    private final Clock clock;

    public PaymentService(LoanRepository loans, PaymentRepository payments, Clock clock) {
        this.loans = loans;
        this.payments = payments;
        this.clock = clock;
    }

    /**
     * Takes a payment. Splitting it, updating the installments and saving the payment happen in
     * one transaction, so a failure halfway leaves no half-paid month behind.
     */
    @Transactional
    public PaymentView pay(long loanId, long amount) {
        // Locks the loan row first: see LoanRepository.findByIdForUpdate.
        Loan loan = loans.findByIdForUpdate(loanId).orElseThrow(() -> new LoanNotFound(loanId));

        List<Owed> owed = loan.getInstallments().stream()
                .filter(i -> i.remaining() > 0)
                .map(i -> new Owed(i.getNumber(), i.interestLeft(), i.principalLeft()))
                .toList();
        List<Allocation> split = PaymentAllocator.allocate(amount, owed);

        Map<Integer, Installment> byNumber = loan.getInstallments().stream()
                .collect(Collectors.toMap(Installment::getNumber, Function.identity()));
        // PostgreSQL keeps microseconds; trimming here makes the POST reply match later GETs.
        Payment payment = new Payment(loan, amount, clock.instant().truncatedTo(ChronoUnit.MICROS));
        for (Allocation part : split) {
            Installment installment = byNumber.get(part.number());
            installment.pay(part.interest(), part.principal());
            payment.addAllocation(installment, part.interest(), part.principal());
        }
        return PaymentView.of(payments.save(payment));
    }

    @Transactional(readOnly = true)
    public List<PaymentView> list(long loanId) {
        if (!loans.existsById(loanId)) {
            throw new LoanNotFound(loanId);
        }
        return payments.findByLoanIdOrderById(loanId).stream().map(PaymentView::of).toList();
    }
}
