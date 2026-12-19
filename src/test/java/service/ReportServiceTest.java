package service;

import model.Payment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Reports: Requirement 20 (Monthly Revenue)")
class ReportServiceTest {

    private ReportService service;
    private List<Payment> payments;

    @BeforeEach
    void setUp() {
        service = new ReportService();
        payments = new ArrayList<>();
    }

    @Nested
    @DisplayName("Req 20: Equivalence partitions")
    class EquivalenceTests {

        @Test
        @Tag("equivalence")
        @DisplayName("EP1: payments in the requested month are summed")
        void sumsMatchingPayments() {
            payments.add(new Payment(100, LocalDate.of(2026, 5, 3)));
            payments.add(new Payment(50, LocalDate.of(2026, 5, 20)));
            assertEquals(150.0, service.monthlyRevenue(payments, 5, 2026));
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP2: payments from other months or years are ignored")
        void ignoresOtherMonthsAndYears() {
            payments.add(new Payment(100, LocalDate.of(2026, 5, 3)));
            payments.add(new Payment(70, LocalDate.of(2026, 6, 3)));
            payments.add(new Payment(30, LocalDate.of(2025, 5, 3)));
            assertEquals(100.0, service.monthlyRevenue(payments, 5, 2026));
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP3: empty list returns 0")
        void emptyList() {
            assertEquals(0.0, service.monthlyRevenue(payments, 5, 2026));
        }

        @Test
        @Tag("equivalence")
        @DisplayName("EP4: null list is rejected")
        void nullList() {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.monthlyRevenue(null, 5, 2026));
            assertEquals("Payments list is required", ex.getMessage());
        }

        @ParameterizedTest(name = "EP5-6: invalid month {0}")
        @ValueSource(ints = {-3, 20})
        @Tag("equivalence")
        void invalidMonth(int month) {
            Exception ex = assertThrows(IllegalArgumentException.class,
                    () -> service.monthlyRevenue(payments, month, 2026));
            assertEquals("Month must be between 1 and 12", ex.getMessage());
        }
    }

    @Nested
    @DisplayName("Req 20: 2-BVA on month (1 and 12)")
    class BoundaryTests {

        @ParameterizedTest(name = "month {0} -> valid")
        @ValueSource(ints = {1, 12})
        @Tag("bva")
        void validBoundaries(int month) {
            assertEquals(0.0, service.monthlyRevenue(payments, month, 2026));
        }

        @ParameterizedTest(name = "month {0} -> invalid")
        @ValueSource(ints = {0, 13})
        @Tag("bva")
        void invalidBoundaries(int month) {
            assertThrows(IllegalArgumentException.class,
                    () -> service.monthlyRevenue(payments, month, 2026));
        }
    }
}