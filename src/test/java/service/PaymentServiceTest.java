package service;

import model.Payment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Payment Service - Requirement 11")
class PaymentServiceTest {

    private PaymentService paymentService;

    private final LocalDate paymentDate =
            LocalDate.of(2026, 12, 28);

    @BeforeEach
    void setUp() {
        paymentService = new PaymentService();
    }

    @Test
    @DisplayName("EP11-1: Accept full payment")
    void shouldAcceptFullPayment() {
        paymentService.recordPayment(
                1, 100.00, 100.00, paymentDate
        );

        assertEquals(100.00,
                paymentService.getTotalPaid(1), 0.001);

        assertEquals(0.00,
                paymentService.getRemainingBalance(1, 100.00), 0.001);

        assertTrue(paymentService.isFullyPaid(1, 100.00));
    }

    @Test
    @DisplayName("EP11-2: Accept partial payment")
    void shouldAcceptPartialPayment() {
        paymentService.recordPayment(
                1, 100.00, 40.00, paymentDate
        );

        assertEquals(40.00,
                paymentService.getTotalPaid(1), 0.001);

        assertEquals(60.00,
                paymentService.getRemainingBalance(1, 100.00), 0.001);

        assertFalse(paymentService.isFullyPaid(1, 100.00));
    }

    @Test
    @DisplayName("EP11-3: Multiple payments should complete balance")
    void shouldCalculateMultiplePayments() {
        paymentService.recordPayment(
                1, 100.00, 30.00, paymentDate
        );

        paymentService.recordPayment(
                1, 100.00, 20.00, paymentDate
        );

        paymentService.recordPayment(
                1, 100.00, 50.00, paymentDate
        );

        assertEquals(100.00,
                paymentService.getTotalPaid(1), 0.001);

        assertEquals(0.00,
                paymentService.getRemainingBalance(1, 100.00), 0.001);
    }

    @Test
    @DisplayName("EP11-4: Reject payment exceeding remaining balance")
    void shouldRejectPaymentExceedingBalance() {
        paymentService.recordPayment(
                1, 100.00, 60.00, paymentDate
        );

        assertThrows(IllegalArgumentException.class, () ->
                paymentService.recordPayment(
                        1, 100.00, 50.00, paymentDate
                )
        );
    }

    @Test
    @DisplayName("EP11-5: Keep subscription payments separate")
    void shouldKeepPaymentsSeparate() {
        paymentService.recordPayment(
                1, 100.00, 30.00, paymentDate
        );

        paymentService.recordPayment(
                2, 200.00, 80.00, paymentDate
        );

        assertEquals(30.00,
                paymentService.getTotalPaid(1), 0.001);

        assertEquals(80.00,
                paymentService.getTotalPaid(2), 0.001);

        assertEquals(70.00,
                paymentService.getRemainingBalance(1, 100.00), 0.001);

        assertEquals(120.00,
                paymentService.getRemainingBalance(2, 200.00), 0.001);
    }

    @Test
    @DisplayName("EP11-6: Reject zero payment")
    void shouldRejectZeroPayment() {
        assertThrows(IllegalArgumentException.class, () ->
                paymentService.recordPayment(
                        1, 100.00, 0.00, paymentDate
                )
        );
    }

    @Test
    @DisplayName("EP11-7: Reject negative payment")
    void shouldRejectNegativePayment() {
        assertThrows(IllegalArgumentException.class, () ->
                paymentService.recordPayment(
                        1, 100.00, -10.00, paymentDate
                )
        );
    }

    @Test
    @DisplayName("EP11-8: Reject payment after full payment")
    void shouldRejectPaymentAfterFullPayment() {
        paymentService.recordPayment(
                1, 100.00, 100.00, paymentDate
        );

        assertThrows(IllegalArgumentException.class, () ->
                paymentService.recordPayment(
                        1, 100.00, 1.00, paymentDate
                )
        );
    }

    @Test
    @DisplayName("EP11-9: Require a valid subscription ID")
    void shouldRejectInvalidSubscriptionId() {
        assertThrows(IllegalArgumentException.class, () ->
                paymentService.recordPayment(
                        0, 100.00, 50.00, paymentDate
                )
        );
    }

    @Test
    @DisplayName("EP11-10: Reject null payment date")
    void shouldRejectNullDate() {
        assertThrows(IllegalArgumentException.class, () ->
                paymentService.recordPayment(
                        1, 100.00, 50.00, null
                )
        );
    }

    @Test
    @DisplayName("EP11-11: Reject invalid final price")
    void shouldRejectInvalidFinalPrice() {
        assertThrows(IllegalArgumentException.class, () ->
                paymentService.recordPayment(
                        1, -100.00, 50.00, paymentDate
                )
        );
    }

    @Test
    @DisplayName("BVA11-1: Accept smallest positive payment")
    void shouldAcceptSmallestPositivePayment() {
        paymentService.recordPayment(
                1, 100.00, 0.01, paymentDate
        );

        assertEquals(0.01,
                paymentService.getTotalPaid(1), 0.001);
    }

    @Test
    @DisplayName("BVA11-2: Accept exact remaining balance")
    void shouldAcceptExactRemainingBalance() {
        paymentService.recordPayment(
                1, 100.00, 60.00, paymentDate
        );

        paymentService.recordPayment(
                1, 100.00, 40.00, paymentDate
        );

        assertEquals(0.00,
                paymentService.getRemainingBalance(1, 100.00), 0.001);
    }

    @Test
    @DisplayName("BVA11-3: Reject payment exceeding balance by 0.01")
    void shouldRejectPaymentExceedingBalanceByOneCent() {
        paymentService.recordPayment(
                1, 100.00, 99.99, paymentDate
        );

        assertThrows(IllegalArgumentException.class, () ->
                paymentService.recordPayment(
                        1, 100.00, 0.02, paymentDate
                )
        );
    }

    @Test
    @DisplayName("BVA11-4: Reject zero payment")
    void shouldRejectZeroAtBoundary() {
        assertThrows(IllegalArgumentException.class, () ->
                paymentService.recordPayment(
                        1, 100.00, 0.00, paymentDate
                )
        );
    }

    @Test
    @DisplayName("Status: New subscription is unpaid")
    void shouldReturnUnpaidStatus() {
        assertEquals(
                PaymentService.PaymentStatus.UNPAID,
                paymentService.getPaymentStatus(1, 100.00)
        );
    }

    @Test
    @DisplayName("Status: Partial payment")
    void shouldReturnPartiallyPaidStatus() {
        paymentService.recordPayment(
                1, 100.00, 40.00, paymentDate
        );

        assertEquals(
                PaymentService.PaymentStatus.PARTIALLY_PAID,
                paymentService.getPaymentStatus(1, 100.00)
        );
    }

    @Test
    @DisplayName("Status: Full payment")
    void shouldReturnPaidStatus() {
        paymentService.recordPayment(
                1, 100.00, 100.00, paymentDate
        );

        assertEquals(
                PaymentService.PaymentStatus.PAID,
                paymentService.getPaymentStatus(1, 100.00)
        );
    }

    @Test
    @DisplayName("Payments: Each payment stores its subscription ID")
    void shouldStoreSubscriptionIdWithPayment() {
        paymentService.recordPayment(
                5, 100.00, 25.00, paymentDate
        );

        Payment payment = paymentService.getPayments().get(0);

        assertEquals(5, payment.getSubscriptionId());
        assertEquals(25.00, payment.getAmount(), 0.001);
        assertEquals(paymentDate, payment.getDate());
    }

    @org.junit.jupiter.api.Test
    void invalidNumbersAreRejected() {
        java.time.LocalDate day = java.time.LocalDate.of(2027, 1, 10);
        double[][] cases = {{Double.NaN, 10}, {0, 10}, {100, Double.NaN}, {100, 0}, {100, 0.001}};
        for (double[] c : cases) {
            org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                    () -> new PaymentService().recordPayment(1, c[0], c[1], day));
        }
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new PaymentService().recordPayment(0, 100, 10, day));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new PaymentService().recordPayment(1, 100, 10, null));
    }
}