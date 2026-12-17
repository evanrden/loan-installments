package io.github.evanrden.loans.latefee;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Late fee rules, read from application.properties (loans.late-fee.*).
 *
 * @param dailyPercent fee per day overdue, as a percent of what is still unpaid on that month
 * @param capPercent   the most one month can ever be charged in late fees, as a percent of its installment
 */
@Validated // checked when the app starts: a missing or negative setting stops startup
@ConfigurationProperties("loans.late-fee")
public record LateFeePolicy(@NotNull @DecimalMin("0") @DecimalMax("5") BigDecimal dailyPercent,
                            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal capPercent) {

    /**
     * The fee for the days after {@code from} up to and including {@code to}, on an unpaid amount
     * that did not change in between. Rounded down to whole rupiah, and never past the cap.
     */
    public long feeFor(long unpaid, long installmentTotal, long alreadyCharged, LocalDate from, LocalDate to) {
        if (unpaid <= 0 || !to.isAfter(from)) {
            return 0;
        }
        long days = ChronoUnit.DAYS.between(from, to);
        long fee = BigDecimal.valueOf(unpaid)
                .multiply(dailyPercent)
                .multiply(BigDecimal.valueOf(days))
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN)
                .longValueExact();
        long cap = BigDecimal.valueOf(installmentTotal)
                .multiply(capPercent)
                .divide(BigDecimal.valueOf(100), 0, RoundingMode.DOWN)
                .longValueExact();
        return Math.max(0, Math.min(fee, cap - alreadyCharged));
    }
}
