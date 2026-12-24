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

        @ParameterizedTest(name = "duration {0} -> {1}% -> final price {2}")
        @CsvSource({"12, 10, 90.00", "3, 0, 100.00"})
        @Tag("equivalence")
        void equivalence(int months, int percent, double price) {
            assertEquals(percent, service.longTermDiscountPercent(months));
            assertEquals(price, service.finalPrice(BASE, percent));
        }

        @ParameterizedTest(name = "BVA12: duration {0} -> {1}%")
        @CsvSource({"5, 0", "6, 10", "7, 10"})
        @Tag("bva")
        void boundary(int months, int percent) {
            assertEquals(percent, service.longTermDiscountPercent(months));
        }
    }

    @Nested
    @DisplayName("Req 13: Student discount")
    class StudentTests {

        @ParameterizedTest(name = "age {0} -> {1}% -> final price {2}")
        @CsvSource({"20, 20, 80.00", "30, 0, 100.00"})
        @Tag("equivalence")
        void equivalence(int age, int percent, double price) {
            assertEquals(percent, service.studentDiscountPercent(age));
            assertEquals(price, service.finalPrice(BASE, percent));
        }

        @ParameterizedTest(name = "BVA13: age {0} -> {1}%")
        @CsvSource({"24, 20", "25, 0", "26, 0"})
        @Tag("bva")
        void boundary(int age, int percent) {
            assertEquals(percent, service.studentDiscountPercent(age));
        }
    }

    @Nested
    @DisplayName("Req 14: Highest discount only")
    class HighestTests {

        @ParameterizedTest(name = "duration {0}, age {1} -> {2}% -> final price {3}")
        @CsvSource({"6, 24, 20, 80.00", "6, 25, 10, 90.00", "5, 24, 20, 80.00", "5, 25, 0, 100.00"})
        @Tag("equivalence")
        void equivalence(int months, int age, int percent, double price) {
            int applied = service.highestDiscountPercent(months, age);
            assertEquals(percent, applied);
            assertEquals(price, service.finalPrice(BASE, applied));
        }

        @Test
        @Tag("bva")
        @DisplayName("BVA14: both discounts are never added together")
        void notCombined() {
            assertNotEquals(30, service.highestDiscountPercent(6, 24));
            assertNotEquals(70.00, service.finalPrice(BASE, service.highestDiscountPercent(6, 24)));
        }
    }
}
