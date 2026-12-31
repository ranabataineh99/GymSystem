package service;

import model.Subscription;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Cancellation: Requirement 10")
class CancellationServiceTest {

    private static final LocalDate START =
            LocalDate.of(2026, 6, 1);

    private CancellationService service;
    private Subscription subscription;

    @BeforeEach
    void setUp() {
        service = new CancellationService();
        subscription = new Subscription(
                START,
                START.plusMonths(1),
                50.00
        );
    }

    @Nested
    @DisplayName("Equivalence Partition Tests")
    class EquivalenceTests {

        @Test
        @Tag("equivalence")
        void fullRefundWithinThreeDays() {
            double refund = service.cancelSubscription(
                    subscription,
                    START.plusDays(2)
            );

            assertEquals(50.00, refund, 0.001);
            assertEquals(50.00, subscription.getRefundAmount(), 0.001);
            assertTrue(subscription.isCancelled());
        }

        @Test
        @Tag("equivalence")
        void noRefundAfterThreeDays() {
            double refund = service.cancelSubscription(
                    subscription,
                    START.plusDays(4)
            );

            assertEquals(0.00, refund, 0.001);
            assertEquals(0.00, subscription.getRefundAmount(), 0.001);
            assertTrue(subscription.isCancelled());
        }

        @Test
        @Tag("equivalence")
        void nullSubscriptionIsRejected() {
            assertEquals(
                    "Subscription not found",
                    assertThrows(
                            IllegalArgumentException.class,
                            () -> service.cancelSubscription(null, START)
                    ).getMessage()
            );
        }

        @Test
        @Tag("equivalence")
        void alreadyCancelledSubscriptionIsRejected() {
            subscription.setCancelled(true);

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.cancelSubscription(subscription, START)
            );
        }

        @Test
        @Tag("equivalence")
        void cancellationBeforeStartIsRejected() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.cancelSubscription(
                            subscription,
                            START.minusDays(1)
                    )
            );

            assertFalse(subscription.isCancelled());
        }

        @Test
        @Tag("equivalence")
        void partialPaymentIsFullyRefunded() {
            Subscription partialSubscription = new Subscription(
                    START,
                    START.plusMonths(1),
                    20.00
            );

            double refund = service.cancelSubscription(
                    partialSubscription,
                    START.plusDays(2)
            );

            assertEquals(20.00, refund, 0.001);
            assertEquals(
                    20.00,
                    partialSubscription.getRefundAmount(),
                    0.001
            );
        }

        @Test
        @Tag("equivalence")
        void zeroPaymentResultsInZeroRefund() {
            Subscription unpaidSubscription = new Subscription(
                    START,
                    START.plusMonths(1),
                    0.00
            );

            double refund = service.cancelSubscription(
                    unpaidSubscription,
                    START.plusDays(1)
            );

            assertEquals(0.00, refund, 0.001);
            assertTrue(unpaidSubscription.isCancelled());
        }
    }

    @Nested
    @DisplayName("Boundary Value Tests")
    class BoundaryTests {

        @Test
        @Tag("bva")
        void dayZeroGetsFullRefund() {
            assertEquals(
                    50.00,
                    service.cancelSubscription(subscription, START),
                    0.001
            );
        }

        @Test
        @Tag("bva")
        void dayTwoGetsFullRefund() {
            assertEquals(
                    50.00,
                    service.cancelSubscription(
                            subscription,
                            START.plusDays(2)
                    ),
                    0.001
            );
        }

        @Test
        @Tag("bva")
        void fourthDayGetsNoRefund() {
            assertEquals(
                    0.00,
                    service.cancelSubscription(
                            subscription,
                            START.plusDays(3)
                    ),
                    0.001
            );
        }

        @Test
        @Tag("bva")
        void dayFourGetsNoRefund() {
            assertEquals(
                    0.00,
                    service.cancelSubscription(
                            subscription,
                            START.plusDays(4)
                    ),
                    0.001
            );
        }

        @Test
        @Tag("bva")
        void dayMinusOneIsRejected() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.cancelSubscription(
                            subscription,
                            START.minusDays(1)
                    )
            );
        }
    }

    @Nested
    @DisplayName("Validation Tests")
    class ValidationTests {

        @Test
        void nullCancellationDateIsRejected() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.cancelSubscription(subscription, null)
            );

            assertFalse(subscription.isCancelled());
        }

        @Test
        void negativeAmountPaidIsRejected() {
            Subscription invalid = new Subscription(
                    START,
                    START.plusMonths(1),
                    -10.00
            );

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.cancelSubscription(invalid, START)
            );

            assertFalse(invalid.isCancelled());
        }

        @Test
        void nanAmountPaidIsRejected() {
            Subscription invalid = new Subscription(
                    START,
                    START.plusMonths(1),
                    Double.NaN
            );

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.cancelSubscription(invalid, START)
            );
        }

        @Test
        void infiniteAmountPaidIsRejected() {
            Subscription invalid = new Subscription(
                    START,
                    START.plusMonths(1),
                    Double.POSITIVE_INFINITY
            );

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.cancelSubscription(invalid, START)
            );
        }

        @Test
        void cancellationDateIsStored() {
            LocalDate cancellationDate = START.plusDays(2);

            service.cancelSubscription(
                    subscription,
                    cancellationDate
            );

            assertEquals(
                    cancellationDate,
                    subscription.getCancellationDate()
            );
        }

        @Test
        void failedCancellationDoesNotChangeSubscription() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.cancelSubscription(
                            subscription,
                            START.minusDays(1)
                    )
            );

            assertFalse(subscription.isCancelled());
            assertNull(subscription.getCancellationDate());
            assertEquals(0.00, subscription.getRefundAmount(), 0.001);
        }
    }

    @Nested
    @DisplayName("Branch Tests")
    class BranchTests {

        @Test
        @Tag("branch")
        void validCancellationPath() {
            assertEquals(
                    50.00,
                    service.cancelSubscription(
                            subscription,
                            START.plusDays(1)
                    ),
                    0.001
            );
        }

        @Test
        @Tag("branch")
        void subscriptionCannotBeCancelledTwice() {
            service.cancelSubscription(
                    subscription,
                    START.plusDays(1)
            );

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.cancelSubscription(
                            subscription,
                            START.plusDays(2)
                    )
            );
        }
    }

    @org.junit.jupiter.api.Test
    void futureCancellationDateIsRejected() {
        java.time.LocalDate today = java.time.LocalDate.of(2027, 1, 10);
        model.Subscription s = new model.Subscription(today, today.plusMonths(1), 50);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new CancellationService().cancelSubscription(s, today.plusDays(1), today));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new CancellationService().cancelSubscription(s, null, today));
        org.junit.jupiter.api.Assertions.assertEquals(50,
                new CancellationService().cancelSubscription(s, today, today));
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new CancellationService().cancelSubscription(
                        new model.Subscription(null, today, 50), today, today));
        s.setCancelled(false);
        s.setAmountPaid(Double.NaN);
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> new CancellationService().cancelSubscription(s, today, today));
    }
}