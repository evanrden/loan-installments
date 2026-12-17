package io.github.evanrden.loans.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.evanrden.loans.payment.PaymentAllocator.Allocation;
import io.github.evanrden.loans.payment.PaymentAllocator.Overpayment;
import io.github.evanrden.loans.payment.PaymentAllocator.Owed;
import java.util.List;
import org.junit.jupiter.api.Test;

class PaymentAllocatorTest {

    // Three months of 26.000 interest + 333.333 principal (the last one 333.334).
    private static final List<Owed> FRESH_LOAN = List.of(
            new Owed(1, 0, 26_000, 333_333),
            new Owed(2, 0, 26_000, 333_333),
            new Owed(3, 0, 26_000, 333_334));

    @Test
    void exactInstallmentPaysThatMonthOnly() {
        assertThat(PaymentAllocator.allocate(359_333, FRESH_LOAN))
                .containsExactly(new Allocation(1, 0, 26_000, 333_333));
    }

    @Test
    void smallPaymentGoesToInterestFirst() {
        assertThat(PaymentAllocator.allocate(30_000, FRESH_LOAN))
                .containsExactly(new Allocation(1, 0, 26_000, 4_000));
    }

    @Test
    void paymentSmallerThanTheInterestPaysOnlyInterest() {
        assertThat(PaymentAllocator.allocate(10_000, FRESH_LOAN))
                .containsExactly(new Allocation(1, 0, 10_000, 0));
    }

    @Test
    void largerPaymentRollsIntoTheNextMonth() {
        assertThat(PaymentAllocator.allocate(400_000, FRESH_LOAN)).containsExactly(
                new Allocation(1, 0, 26_000, 333_333),
                new Allocation(2, 0, 26_000, 14_667));
    }

    @Test
    void partlyPaidMonthIsFinishedBeforeTheNextOne() {
        List<Owed> owed = List.of(new Owed(1, 0, 0, 303_333), new Owed(2, 0, 26_000, 333_333));

        assertThat(PaymentAllocator.allocate(359_333, owed)).containsExactly(
                new Allocation(1, 0, 0, 303_333),
                new Allocation(2, 0, 26_000, 30_000));
    }

    @Test
    void payingEverythingClearsEveryMonth() {
        List<Allocation> all = PaymentAllocator.allocate(1_078_000, FRESH_LOAN);

        assertThat(all).hasSize(3);
        assertThat(all.stream().mapToLong(Allocation::total).sum()).isEqualTo(1_078_000);
    }

    @Test
    void allocationsAlwaysAddUpToThePayment() {
        for (long amount = 1; amount <= 1_078_000; amount += 7_919) {
            long sum = PaymentAllocator.allocate(amount, FRESH_LOAN).stream().mapToLong(Allocation::total).sum();
            assertThat(sum).as("payment of %d", amount).isEqualTo(amount);
        }
    }

    @Test
    void refusesToTakeMoreThanIsOwed() {
        assertThatThrownBy(() -> PaymentAllocator.allocate(1_078_001, FRESH_LOAN))
                .isInstanceOf(Overpayment.class)
                .hasMessageContaining("1078000");
    }

    @Test
    void refusesZeroOrNegativePayments() {
        assertThatThrownBy(() -> PaymentAllocator.allocate(0, FRESH_LOAN))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> PaymentAllocator.allocate(-5, FRESH_LOAN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
