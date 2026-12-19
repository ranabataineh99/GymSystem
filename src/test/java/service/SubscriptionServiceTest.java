package service;

import model.Subscription;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Subscriptions: Requirement 9 (Renewal)")
class SubscriptionServiceTest {

    private static final LocalDate END_DATE = LocalDate.of(2026, 6, 1);
    private static final LocalDate TODAY = LocalDate.of(2026, 5, 20);

    private SubscriptionService service;
    private Subscription subscription;

    @BeforeEach
    void setUp() {
        service = new SubscriptionService();
        subscription = new Subscription(END_DATE);
    }

    @Nested
    @DisplayName("Req 9: Equivalence partitions")
    class EquivalenceTests {

        @Test
        @Tag("equivalence")
        @DisplayName("EP1: active subscription, valid months")
        void validRenewal() {
            assertEquals("Subscription renewed",
                    service.renewSubscription(subscription, 3, TODAY));
            assertEquals(LocalDate.of(2026, 9, 1), subscription.getEndDate());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP2: subscription is null")
        void nullSubscription() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.renewSubscription(null, 3, TODAY));
            assertEquals("Subscription not found", ex.getMessage());
        }

        @ParameterizedTest(name = "EP3-4: invalid months {0}")
        @ValueSource(ints = {-5, 20})
        @Tag("equivalence")
        void invalidMonths(int months) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.renewSubscription(subscription, months, TODAY));
            assertEquals("Months must be between 1 and 12", ex.getMessage());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP5: expired for more than 7 days")
        void expiredTooLong() {
            LocalDate lateToday = END_DATE.plusDays(30);
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.renewSubscription(subscription, 3, lateToday));
            assertEquals("Subscription expired, please subscribe again", ex.getMessage());
        }
    }

    @Nested
    @DisplayName("Req 9: 2-BVA")
    class BoundaryTests {

        @ParameterizedTest(name = "months {0} -> valid")
        @ValueSource(ints = {1, 12})
        @Tag("bva")
        void validMonthBoundaries(int months) {
            assertEquals("Subscription renewed",
                    service.renewSubscription(subscription, months, TODAY));
        }

        @ParameterizedTest(name = "months {0} -> invalid")
        @ValueSource(ints = {0, 13})
        @Tag("bva")
        void invalidMonthBoundaries(int months) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.renewSubscription(subscription, months, TODAY));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA: expired exactly 7 days ago -> still allowed")
        void sevenDaysAfterExpiry() {
            LocalDate day7 = END_DATE.plusDays(7);
            assertEquals("Subscription renewed",
                    service.renewSubscription(subscription, 3, day7));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA: expired 8 days ago -> rejected")
        void eightDaysAfterExpiry() {
            LocalDate day8 = END_DATE.plusDays(8);
            assertThrows(IllegalArgumentException.class,
                    () -> service.renewSubscription(subscription, 3, day8));
        }
    }
}