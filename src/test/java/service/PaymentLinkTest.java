package service;

import db.Database;
import db.PaymentStore;
import db.ScheduleStore;
import org.junit.jupiter.api.Test;
import java.sql.*;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;

class PaymentLinkTest {
    @Test
    void paymentsAreLinkedToInstallmentsAndCannotExceedBalance() throws SQLException {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite::memory:"); Statement st = c.createStatement()) {
            Database.init(c);
            st.execute("INSERT INTO members(name, age) VALUES ('A', 20)");
            st.execute("INSERT INTO plans(name, price, duration_months) VALUES ('P', 30, 1)");
            st.execute("INSERT INTO subscriptions(member_id, plan_id, start_date, end_date, final_price) "
                    + "VALUES (1, 1, '2027-01-01', '2027-02-01', 30)");
            PaymentService service = new PaymentService();
            LocalDate start = LocalDate.of(2027, 1, 1);
            ScheduleStore.save(c, 1, PaymentService.Frequency.WEEKLY,
                    service.buildAutoSchedule(30, 1, start, start.plusMonths(1), start)); // 1.50 + 3 x 9.50
            PaymentStore.recordInitial(c, 1, 1.50, "2027-01-01");
            PaymentStore.record(c, 1, 4, "2027-01-02", "");
            PaymentStore.record(c, 1, 10, "2027-01-03", "");
            try (ResultSet rs = st.executeQuery("SELECT group_concat(payment_id || ':' || installment_seq || ':' || amount, ' ') "
                    + "FROM (SELECT * FROM payment_allocations ORDER BY payment_id, installment_seq)")) {
                rs.next();
                assertEquals("1:0:1.5 2:1:4.0 3:1:5.5 3:2:4.5", rs.getString(1));
            }
            assertThrows(IllegalArgumentException.class, () -> PaymentStore.record(c, 1, 14.51, "2027-01-04", ""));
            assertEquals(0, PaymentStore.record(c, 1, 14.50, "2027-01-04", ""));
        }
    }

    @Test
    void backdatedPaymentKeepsScheduleAndLinksTheSame() throws SQLException {
        try (Connection c = DriverManager.getConnection("jdbc:sqlite::memory:"); Statement st = c.createStatement()) {
            Database.init(c);
            st.execute("INSERT INTO members(name, age) VALUES ('A', 20)");
            st.execute("INSERT INTO plans(name, price, duration_months) VALUES ('P', 30, 3)");
            st.execute("INSERT INTO subscriptions(member_id, plan_id, start_date, end_date, final_price) "
                    + "VALUES (1, 1, '2026-12-01', '2027-03-01', 30)");
            ScheduleStore.save(c, 1, PaymentService.Frequency.MONTHLY, new PaymentService()
                    .buildSchedule(30, 3, PaymentService.Frequency.MONTHLY, LocalDate.of(2026, 12, 1)));
            PaymentStore.record(c, 1, 10, "2026-12-20", "");
            PaymentStore.record(c, 1, 10, "2026-12-10", "");
            try (ResultSet rs = st.executeQuery("SELECT payment_id FROM payment_allocations WHERE installment_seq = 1")) {
                rs.next();
                assertEquals(2, rs.getInt(1)); // the earlier date pays first
            }
            assertEquals(LocalDate.of(2026, 12, 10),
                    ScheduleStore.states(c, 1, LocalDate.of(2026, 12, 31)).get(0).paidOn());
        }
    }

    @Test
    void oldSubscriptionScheduleCannotPassTheEnd() {
        LocalDate start = LocalDate.of(2027, 1, 1);
        LocalDate end = start.plusMonths(6);
        PaymentService service = new PaymentService();
        assertEquals(6, service.buildSchedule(60, 6, PaymentService.Frequency.MONTHLY, start, end).size());
        assertThrows(IllegalArgumentException.class, () -> service.buildSchedule(
                60, 6, PaymentService.Frequency.MONTHLY, start.plusMonths(5), end));
    }

    @Test
    void renewalDoesNotExtendTheInstallmentPeriod() {
        LocalDate start = LocalDate.of(2027, 1, 1);
        var renewed = new db.LegacySubscription(start, start.plusMonths(9), 60, 6);
        assertEquals(start.plusMonths(6), renewed.planEnd());
        PaymentService service = new PaymentService();
        assertThrows(IllegalArgumentException.class, () -> service.buildSchedule(
                60, 6, PaymentService.Frequency.MONTHLY, start.plusMonths(2), renewed.planEnd()));
    }

    @Test
    void futureCancellationDateIsRejected() {
        LocalDate today = LocalDate.of(2027, 1, 2);
        var sub = new model.Subscription(today.minusDays(1), today.plusMonths(1), 10);
        assertThrows(IllegalArgumentException.class,
                () -> new CancellationService().cancelSubscription(sub, today.plusDays(1), today));
    }
}
