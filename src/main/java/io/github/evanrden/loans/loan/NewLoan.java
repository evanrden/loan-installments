package io.github.evanrden.loans.loan;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

/** The body of POST /loans. Like a Laravel form request: the rules sit next to the fields. */
public record NewLoan(
        @Min(100_000) @Max(100_000_000) long principal,
        @Min(1) @Max(60) int tenorMonths,
        @NotNull @DecimalMin("0") @DecimalMax("10") @Digits(integer = 2, fraction = 2) BigDecimal monthlyRatePercent,
        @NotNull LocalDate startDate) {
}
