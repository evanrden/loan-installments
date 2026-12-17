package io.github.evanrden.loans.payment;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/loans/{loanId}/payments")
public class PaymentController {

    private final PaymentService service;

    public PaymentController(PaymentService service) {
        this.service = service;
    }

    /**
     * The client makes up one key per payment (a UUID, for example) and sends the same key again
     * if it retries. A missing header is a 400.
     */
    @PostMapping
    public ResponseEntity<PaymentView> pay(@PathVariable long loanId,
                                           @RequestHeader("Idempotency-Key") String idempotencyKey,
                                           @Valid @RequestBody NewPayment request) {
        PaymentResult result = service.pay(loanId, request.amount(), idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED)
                .header("Idempotent-Replayed", String.valueOf(result.replayed()))
                .body(result.payment());
    }

    @GetMapping
    public List<PaymentView> list(@PathVariable long loanId) {
        return service.list(loanId);
    }
}
