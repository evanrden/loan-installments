package io.github.evanrden.loans.loan;

import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/loans")
public class LoanController {

    private final LoanService service;

    public LoanController(LoanService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<LoanView> create(@Valid @RequestBody NewLoan request) {
        LoanView loan = service.create(request);
        return ResponseEntity.created(URI.create("/loans/" + loan.id())).body(loan);
    }

    @GetMapping("/{id}")
    public LoanView get(@PathVariable long id) {
        return service.get(id);
    }
}
