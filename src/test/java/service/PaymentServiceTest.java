package service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Payments: Requirement 11")
class PaymentServiceTest {

    private static final double PRICE = 50.00;
    private static final LocalDate TODAY = LocalDate.of(2026, 6, 1);

    private PaymentService service;

    @BeforeEach
    void setUp() {
        service = new PaymentService();
    }

    @Nested
    @DisplayName("Req 11: Equivalence partitions")
    class EquivalenceTests {

        @Test
        @Tag("equivalence")
        @DisplayName("EP11-1: amount equals plan price")
        void exactAmount() {
            assertEquals("Payment recorded", service.recordPayment(PRICE, 50.00, TODAY));
            assertEquals(1, service.getPayments().size());
            assertEquals(50.00, service.getPayments().get(0).getAmount());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP11-2: amount lower than plan price")
        void lowerAmount() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.recordPayment(PRICE, 49.99, TODAY));
            assertEquals("Payment amount must equal plan price", ex.getMessage());
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP11-3: amount higher than plan price")
        void higherAmount() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.recordPayment(PRICE, 50.01, TODAY));
            assertEquals("Payment amount must equal plan price", ex.getMessage());
        }

        @ParameterizedTest(name = "EP11-4/5: amount {0} -> must be greater than zero")
        @ValueSource(doubles = {0.00, -1.00})
        @Tag("equivalence")
        void nonPositiveAmount(double amount) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.recordPayment(PRICE, amount, TODAY));
            assertEquals("Payment amount must be greater than zero", ex.getMessage());
            assertTrue(service.getPayments().isEmpty());
        }
    }

    @Nested
    @DisplayName("Req 11: 2-BVA")
    class BoundaryTests {

        @Test
        @Tag("bva")
        @DisplayName("BVA11-1/3: 49.99 and 50.01 are rejected")
        void aroundPrice() {
            assertThrows(IllegalArgumentException.class, () -> service.recordPayment(PRICE, 49.99, TODAY));
            assertThrows(IllegalArgumentException.class, () -> service.recordPayment(PRICE, 50.01, TODAY));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA11-2: 50.00 is accepted")
        void exactPrice() {
            assertEquals("Payment recorded", service.recordPayment(PRICE, 50.00, TODAY));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA11-4: 0.00 -> greater than zero error")
        void zeroAmount() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.recordPayment(PRICE, 0.00, TODAY));
            assertEquals("Payment amount must be greater than zero", ex.getMessage());
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA11-5: 0.01 -> equal to plan price error")
        void smallestPositive() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.recordPayment(PRICE, 0.01, TODAY));
            assertEquals("Payment amount must equal plan price", ex.getMessage());
        }
    }
}
