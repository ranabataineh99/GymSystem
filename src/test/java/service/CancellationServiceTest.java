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

    private static final LocalDate START = LocalDate.of(2026, 6, 1);

    private CancellationService service;
    private Subscription subscription;

    @BeforeEach
    void setUp() {
        service = new CancellationService();
        subscription = new Subscription(START, START.plusMonths(1), 50.00);
    }

    @Nested
    @DisplayName("Req 10: Equivalence partitions")
    class EquivalenceTests {

        @Test
        @Tag("equivalence")
        @DisplayName("EP10-1: cancelled on day 3 -> full refund")
        void fullRefund() {
            assertEquals(50.00, service.cancelSubscription(subscription, LocalDate.of(2026, 6, 4)));
            assertTrue(subscription.isCancelled());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP10-2: cancelled after day 3 -> no refund")
        void noRefund() {
            assertEquals(0.00, service.cancelSubscription(subscription, LocalDate.of(2026, 6, 5)));
            assertTrue(subscription.isCancelled());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP10-3: subscription is null")
        void nullSubscription() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.cancelSubscription(null, START));
            assertEquals("Subscription not found", ex.getMessage());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP10-4: subscription already cancelled")
        void alreadyCancelled() {
            subscription.setCancelled(true);
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.cancelSubscription(subscription, START));
            assertEquals("Subscription already cancelled", ex.getMessage());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP10-5: cancellation date before start date")
        void beforeStartDate() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.cancelSubscription(subscription, LocalDate.of(2026, 5, 20)));
            assertEquals("Cancellation date cannot be before start date", ex.getMessage());
            assertFalse(subscription.isCancelled());
        }
    }

    @Nested
    @DisplayName("Req 10: 2-BVA")
    class BoundaryTests {

        @Test
        @Tag("bva")
        @DisplayName("BVA10-1: elapsed day 2 -> full refund")
        void dayTwo() {
            assertEquals(50.00, service.cancelSubscription(subscription, START.plusDays(2)));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA10-2: elapsed day 0 -> full refund")
        void dayZero() {
            assertEquals(50.00, service.cancelSubscription(subscription, START));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA10-3: elapsed day 3 -> full refund")
        void dayThree() {
            assertEquals(50.00, service.cancelSubscription(subscription, START.plusDays(3)));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA10-4: elapsed day 4 -> no refund")
        void dayFour() {
            assertEquals(0.00, service.cancelSubscription(subscription, START.plusDays(4)));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA10-5: elapsed day -1 -> rejected")
        void dayMinusOne() {
            assertThrows(IllegalArgumentException.class,
                    () -> service.cancelSubscription(subscription, START.minusDays(1)));
        }
    }

    @Nested
    @DisplayName("Req 10: Branch coverage")
    class BranchTests {

        @Test
        @Tag("branch")
        @DisplayName("BR10-2/4/6/7: valid subscription continues to the refund check")
        void validSubscriptionPath() {
            assertEquals(50.00, service.cancelSubscription(subscription, START.plusDays(1)));
        }

        @Test
        @Tag("branch")
        @DisplayName("Cancelled subscription keeps the cancelled flag and cannot be cancelled twice")
        void cannotCancelTwice() {
            service.cancelSubscription(subscription, START.plusDays(1));
            assertThrows(IllegalArgumentException.class,
                    () -> service.cancelSubscription(subscription, START.plusDays(2)));
        }
    }
}
