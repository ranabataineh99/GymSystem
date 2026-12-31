package service;

import model.Installment;
import model.Payment;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static service.PaymentService.Frequency.*;
import static service.PaymentService.PaymentStatus.*;

@DisplayName("Payment schedule and installment status")
class PaymentScheduleTest {

    private final PaymentService service = new PaymentService();
    private final LocalDate jan5 = LocalDate.of(2027, 1, 5);

    @Test
    @DisplayName("6 months, monthly, from 5 January")
    void monthlySchedule() {
        List<Installment> s = service.buildSchedule(120, 6, MONTHLY, jan5);
        assertEquals(6, s.size());
        assertEquals(jan5.plusMonths(5), s.get(5).dueDate());
        assertEquals(20.0, s.get(0).amount());
    }

    @Test
    @DisplayName("Rounding: installments add up to the price")
    void roundingGoesToLast() {
        List<Installment> s = service.buildSchedule(100, 3, MONTHLY, jan5);
        assertEquals(33.33, s.get(0).amount());
        assertEquals(33.34, s.get(2).amount());
    }

    @Test
    @DisplayName("Quarterly, 4 months: proportional to covered months")
    void unevenQuarterly() {
        List<Installment> s = service.buildSchedule(80, 4, QUARTERLY, jan5);
        assertEquals(List.of(60.0, 20.0), s.stream().map(Installment::amount).toList());
        assertEquals(jan5.plusMonths(3), s.get(1).dueDate());
    }

    @Test
    @DisplayName("One-time is a single installment")
    void oneTime() {
        assertEquals(1, service.buildSchedule(90, 12, ONE_TIME, jan5).size());
    }

    @Test
    @DisplayName("End of month dates do not drift")
    void endOfMonth() {
        List<Installment> s = service.buildSchedule(90, 3, MONTHLY, LocalDate.of(2027, 1, 31));
        assertEquals(LocalDate.of(2027, 2, 28), s.get(1).dueDate());
        assertEquals(LocalDate.of(2027, 3, 31), s.get(2).dueDate());
    }

    @Test
    @DisplayName("Frequency and first due date are required")
    void requiredFields() {
        assertThrows(IllegalArgumentException.class, () -> service.buildSchedule(90, 3, null, jan5));
        assertThrows(IllegalArgumentException.class, () -> service.buildSchedule(90, 3, MONTHLY, null));
    }

    @Test
    @DisplayName("Payments cover the oldest installment first")
    void allocation() {
        List<Installment> s = service.buildSchedule(90, 3, MONTHLY, jan5);
        var states = service.allocate(s, List.of(new Payment(1, 45, jan5)), jan5);
        assertEquals(List.of(PAID, PARTIALLY_PAID, UNPAID), states.stream().map(x -> x.status()).toList());
        assertEquals(15.0, states.get(1).remaining());
    }

    @Test
    @DisplayName("Not overdue on the due date, overdue only after 7 grace days, even if partly paid")
    void overdueBoundary() {
        List<Installment> s = service.buildSchedule(30, 1, ONE_TIME, jan5);
        List<Payment> part = List.of(new Payment(1, 10, jan5));
        assertEquals(PARTIALLY_PAID, service.allocate(s, part, jan5).get(0).status());
        assertEquals(PARTIALLY_PAID, service.allocate(s, part, jan5.plusDays(7)).get(0).status());
        assertEquals(OVERDUE, service.allocate(s, part, jan5.plusDays(8)).get(0).status());
    }

    @Test
    @DisplayName("Settlement date is the payment that completed the installment")
    void settlementDate() {
        List<Installment> s = service.buildSchedule(30, 1, ONE_TIME, jan5);
        var state = service.allocate(s, List.of(new Payment(1, 20, jan5.plusDays(12)),
                new Payment(1, 10, jan5)), jan5.plusDays(40)).get(0);
        assertEquals(jan5.plusDays(12), state.paidOn());
    }
}
