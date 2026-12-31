package service;

import db.StudentVerifications;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Specification cases not covered elsewhere")
class SpecCoverageTest {
    private final PaymentService payments = new PaymentService();
    private final LocalDate start = LocalDate.of(2027, 1, 1);

    @Test
    @DisplayName("2 months every 2 weeks, 3 months every 3 weeks, a year monthly")
    void remainingDurations() {
        assertDueDates(2, start.plusWeeks(2), start.plusWeeks(4));
        assertDueDates(3, start.plusWeeks(3), start.plusWeeks(6));
        assertDueDates(12, start.plusMonths(1), start.plusMonths(2));
    }

    private void assertDueDates(int months, LocalDate first, LocalDate second) {
        var s = payments.buildAutoSchedule(120, months, start, start.plusMonths(months), start);
        assertEquals(first, s.get(1).dueDate());
        assertEquals(second, s.get(2).dueDate());
    }

    @Test
    @DisplayName("A student type without the confirmation gets no discount")
    void declarationRequired() {
        DiscountService discounts = new DiscountService();
        var type = DiscountService.StudentType.UNIVERSITY;
        assertEquals(0, discounts.studentDiscountPercent(type, StudentVerifications.status(type, false)));
        assertEquals(20, discounts.studentDiscountPercent(type, StudentVerifications.status(type, true)));
    }
}
