
package service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Discounts: Requirements 12, 13, 14")
class DiscountServiceTest {

    private static final double BASE = 100.00;

    private DiscountService service;

    @BeforeEach
    void setUp() {
        service = new DiscountService();
    }

    @Nested
    @DisplayName("Req 12: Long-term discount")
    class LongTermTests {

        @ParameterizedTest
        @CsvSource({
                "3, 0, 100.00",
                "5, 0, 100.00",
                "6, 10, 90.00",
                "7, 10, 90.00",
                "12, 10, 90.00"
        })
        @Tag("equivalence")
        void longTermDiscount(int months, int percent, double price) {
            assertEquals(percent, service.longTermDiscountPercent(months));
            assertEquals(price, service.finalPrice(BASE, percent), 0.001);
        }

        @Test
        void negativeDurationIsRejected() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.longTermDiscountPercent(-1)
            );
        }
    }

    @Nested
    @DisplayName("Req 13: Student discount")
    class StudentTests {

        @ParameterizedTest
        @CsvSource({
                "UNIVERSITY, VERIFIED, 20",
                "TAWJIHI, VERIFIED, 20",
                "UNIVERSITY, PENDING, 0",
                "TAWJIHI, PENDING, 0",
                "UNIVERSITY, REJECTED, 0",
                "TAWJIHI, REJECTED, 0",
                "NONE, VERIFIED, 0",
                "NONE, PENDING, 0",
                "NONE, REJECTED, 0"
        })
        @Tag("equivalence")
        void studentEligibility(
                DiscountService.StudentType type,
                DiscountService.VerificationStatus status,
                int expected
        ) {
            assertEquals(
                    expected,
                    service.studentDiscountPercent(type, status)
            );
        }

        @Test
        @DisplayName("Null student type is rejected")
        void nullStudentType() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.studentDiscountPercent(
                            null,
                            DiscountService.VerificationStatus.VERIFIED
                    )
            );
        }

        @Test
        @DisplayName("Null verification status is rejected")
        void nullVerificationStatus() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.studentDiscountPercent(
                            DiscountService.StudentType.UNIVERSITY,
                            null
                    )
            );
        }

        @Test
        @DisplayName("Age alone does not grant a student discount")
        void ageDoesNotGrantDiscount() {
            assertEquals(0, service.studentDiscountPercent(20));
            assertEquals(0, service.studentDiscountPercent(25));
            assertEquals(0, service.studentDiscountPercent(30));
        }
    }

    @Nested
    @DisplayName("Req 14: Highest discount only")
    class HighestTests {

        @Test
        void studentDiscountIsHigher() {
            int applied = service.highestDiscountPercent(
                    6,
                    DiscountService.StudentType.UNIVERSITY,
                    DiscountService.VerificationStatus.VERIFIED
            );

            assertEquals(20, applied);
            assertEquals(80.00, service.finalPrice(BASE, applied), 0.001);
        }

        @Test
        void longTermDiscountOnly() {
            int applied = service.highestDiscountPercent(
                    6,
                    DiscountService.StudentType.NONE,
                    DiscountService.VerificationStatus.PENDING
            );

            assertEquals(10, applied);
            assertEquals(90.00, service.finalPrice(BASE, applied), 0.001);
        }

        @Test
        void noEligibleDiscount() {
            int applied = service.highestDiscountPercent(
                    3,
                    DiscountService.StudentType.NONE,
                    DiscountService.VerificationStatus.REJECTED
            );

            assertEquals(0, applied);
            assertEquals(100.00, service.finalPrice(BASE, applied), 0.001);
        }

        @Test
        @DisplayName("Both discounts are never added together")
        void notCombined() {
            int applied = service.highestDiscountPercent(
                    6,
                    DiscountService.StudentType.TAWJIHI,
                    DiscountService.VerificationStatus.VERIFIED
            );

            assertEquals(20, applied);
            assertNotEquals(30, applied);
            assertEquals(80.00, service.finalPrice(BASE, applied), 0.001);
        }
    }

    @Nested
    @DisplayName("Final price validation")
    class FinalPriceTests {

        @Test
        void calculatesDiscountedPrice() {
            assertEquals(80.00, service.finalPrice(100, 20), 0.001);
        }

        @Test
        void roundsToTwoDecimalPlaces() {
            assertEquals(79.99, service.finalPrice(99.99, 20), 0.001);
        }

        @Test
        void zeroDiscountKeepsOriginalPrice() {
            assertEquals(49.99, service.finalPrice(49.99, 0), 0.001);
        }

        @Test
        void oneHundredPercentDiscountReturnsZero() {
            assertEquals(0.00, service.finalPrice(100, 100), 0.001);
        }

        @Test
        void negativePriceIsRejected() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.finalPrice(-10, 20)
            );
        }

        @Test
        void invalidDiscountIsRejected() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.finalPrice(100, 101)
            );

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.finalPrice(100, -1)
            );
        }

        @Test
        void nonFinitePriceIsRejected() {
            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.finalPrice(Double.NaN, 10)
            );

            assertThrows(
                    IllegalArgumentException.class,
                    () -> service.finalPrice(Double.POSITIVE_INFINITY, 10)
            );
        }
    }
}
