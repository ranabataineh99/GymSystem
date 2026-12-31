package service;

import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class AutoScheduleTest {
    private final PaymentService service = new PaymentService();
    private final LocalDate start = LocalDate.of(2027, 1, 1);

    private java.util.List<model.Installment> schedule(double total, int months) {
        return service.buildAutoSchedule(total, months, start, start.plusMonths(months), start);
    }

    @Test
    void fivePercentAfterDiscount() {
        assertEquals(4, service.initialPayment(80));
        assertEquals(3.75, service.initialPayment(75));
    }

    @Test
    void oneMonthIsWeekly() {
        var s = schedule(40, 1);
        assertEquals(4, s.size());
        assertEquals(2, s.get(0).amount());
        assertEquals(start.plusWeeks(1), s.get(1).dueDate());
        assertEquals(start.plusWeeks(3), s.get(3).dueDate());
    }

    @Test
    void everyDurationAddsUpAndSkipsLastWeek() {
        for (int months = 1; months <= 12; months++) {
            var s = schedule(99.99, months);
            long cents = s.stream().mapToLong(i -> Math.round(i.amount() * 100)).sum();
            assertEquals(9999, cents);
            LocalDate limit = start.plusMonths(months).minusDays(7);
            assertTrue(s.stream().noneMatch(i -> i.dueDate().isAfter(limit)));
        }
    }

    @Test
    void sixMonthsIsMonthly() {
        var s = schedule(120, 6);
        assertEquals(6, s.size());
        assertEquals(start.plusMonths(5), s.get(5).dueDate());
        assertEquals(22.8, s.get(1).amount());
    }

    @Test
    void rejectsZeroPrice() {
        assertThrows(IllegalArgumentException.class, () -> schedule(0, 1));
    }
}
