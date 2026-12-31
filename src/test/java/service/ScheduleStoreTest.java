package service;

import db.Database;
import db.ScheduleStore;
import org.junit.jupiter.api.*;

import java.sql.*;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Late fees stored in the database (in-memory SQLite)")
class ScheduleStoreTest {

    private Connection c;
    private final LocalDate due = LocalDate.of(2027, 1, 5);

    @BeforeEach
    void setUp() throws SQLException {
        c = DriverManager.getConnection("jdbc:sqlite::memory:");
        Database.init(c);
        run("INSERT INTO members(name, age) VALUES ('Lina', 24)");
        run("INSERT INTO plans(name, price, duration_months) VALUES ('Two', 60, 2)");
        run("INSERT INTO subscriptions(member_id, plan_id, start_date, end_date, final_price) "
                + "VALUES (1, 1, '2027-01-05', '2027-03-05', 60)");
        ScheduleStore.save(c, 1, PaymentService.Frequency.MONTHLY,
                new PaymentService().buildSchedule(60, 2, PaymentService.Frequency.MONTHLY, due));
    }

    @AfterEach
    void tearDown() throws SQLException {
        c.close();
    }

    @Test
    @DisplayName("No row during the grace period, 1 JOD on day 8")
    void grace() throws SQLException {
        ScheduleStore.refreshLateFees(c, due.plusDays(7));
        assertEquals(0, value("SELECT COUNT(*) FROM late_fees"));
        ScheduleStore.refreshLateFees(c, due.plusDays(8));
        assertEquals(1, value("SELECT amount FROM late_fees"));
    }

    @Test
    @DisplayName("One 30 JOD cap for the whole subscription, also after expiry, without duplicates")
    void independentFees() throws SQLException {
        LocalDate later = LocalDate.of(2027, 6, 1);
        ScheduleStore.refreshLateFees(c, later);
        ScheduleStore.refreshLateFees(c, later);
        assertEquals(1, value("SELECT COUNT(*) FROM late_fees"));
        assertEquals(30, value("SELECT SUM(amount) FROM late_fees"));
    }

    @Test
    @DisplayName("Fee stops growing once the installment is paid, and remains owed")
    void stopsAtSettlement() throws SQLException {
        run("INSERT INTO payments(member_id, subscription_id, amount, date) VALUES (1, 1, 30, '2027-01-15')");
        ScheduleStore.refreshLateFees(c, due.plusDays(25));
        assertEquals(3, value("SELECT amount FROM late_fees WHERE installment_seq=1"));
    }

    @Test
    @DisplayName("Paying a fee, then more days pass: only the difference is owed")
    void payThenGrow() throws SQLException {
        assertEquals(0, value("SELECT COUNT(*) FROM late_fees"));
        ScheduleStore.refreshLateFees(c, due.plusDays(10));
        int id = (int) value("SELECT id FROM late_fees");
        assertEquals(3, ScheduleStore.payLateFee(c, id, due.plusDays(10)));
        assertThrows(IllegalArgumentException.class, () -> ScheduleStore.payLateFee(c, id, due.plusDays(10)));
        assertEquals(2, ScheduleStore.payLateFee(c, id, due.plusDays(12)));
        assertEquals(5, value("SELECT SUM(amount) FROM payments WHERE note='Late fee payment'"));
    }

    @Test
    @DisplayName("A backdated payment removes a fee that should not exist")
    void backdatedPayment() throws SQLException {
        ScheduleStore.refreshLateFees(c, due.plusDays(10));
        run("INSERT INTO payments(member_id, subscription_id, amount, date) VALUES (1, 1, 30, '2027-01-05')");
        ScheduleStore.refreshLateFees(c, due.plusDays(10));
        assertEquals(0, value("SELECT COUNT(*) FROM late_fees"));
    }

    @Test
    @DisplayName("Cancellation stops new fees")
    void cancellation() throws SQLException {
        run("UPDATE subscriptions SET cancelled=1, cancellation_date='2027-01-07'");
        ScheduleStore.refreshLateFees(c, due.plusDays(90));
        assertEquals(0, value("SELECT COUNT(*) FROM late_fees"));
    }

    @Test
    @DisplayName("Migration keeps old paid fees as paid and can run twice")
    void migration() throws SQLException {
        run("INSERT INTO late_fees(member_id, subscription_id, end_date_snapshot, days_late, amount, paid, calculated_date) "
                + "VALUES (1, 1, '2026-12-01', 10, 3, 1, '2026-12-11')");
        Database.init(c);
        Database.init(c);
        assertEquals(3, value("SELECT paid_amount FROM late_fees"));
    }

    @Test
    @DisplayName("Old unpaid fees above 30 JOD are reduced to the cap, oldest kept first")
    void oldFeesAboveCap() throws SQLException {
        oldFee("2026-10-01", 20, 0);
        oldFee("2026-11-01", 25, 0);
        oldFee("2026-12-01", 8, 0);
        LocalDate later = LocalDate.of(2027, 6, 1);
        ScheduleStore.refreshLateFees(c, later);
        ScheduleStore.refreshLateFees(c, later);
        assertEquals(30, value("SELECT SUM(amount) FROM late_fees"));
        assertEquals(20, value("SELECT amount FROM late_fees WHERE end_date_snapshot='2026-10-01'"));
        assertEquals(10, value("SELECT amount FROM late_fees WHERE end_date_snapshot='2026-11-01'"));
        assertEquals(2, value("SELECT COUNT(*) FROM late_fees"));
    }

    @Test
    @DisplayName("Trimming old fees never lowers money already paid")
    void oldPaidFeesKept() throws SQLException {
        oldFee("2026-10-01", 20, 0);
        oldFee("2026-11-01", 25, 25);
        oldFee("2026-12-01", 10, 4);
        ScheduleStore.refreshLateFees(c, due);
        assertEquals(25, value("SELECT amount FROM late_fees WHERE end_date_snapshot='2026-11-01'"));
        assertEquals(4, value("SELECT amount FROM late_fees WHERE end_date_snapshot='2026-12-01'"));
        assertEquals(1, value("SELECT paid FROM late_fees WHERE end_date_snapshot='2026-12-01'"));
        assertEquals(1, value("SELECT amount - paid_amount FROM late_fees WHERE end_date_snapshot='2026-10-01'"));
        assertEquals(30, value("SELECT SUM(amount) FROM late_fees"));
    }

    @Test
    @DisplayName("Old fees are trimmed for a subscription without a payment schedule too")
    void oldFeesWithoutSchedule() throws SQLException {
        run("UPDATE subscriptions SET payment_frequency=NULL");
        oldFee("2026-10-01", 30, 0);
        oldFee("2026-11-01", 15, 0);
        ScheduleStore.refreshLateFees(c, due);
        assertEquals(30, value("SELECT SUM(amount) FROM late_fees"));
    }

    @Test
    @DisplayName("Old paid and unpaid fees with installment fees stay within the cap")
    void mixedFeesWithinCap() throws SQLException {
        // An installment fee of 13 JOD is charged and paid first
        ScheduleStore.refreshLateFees(c, due.plusDays(20));
        ScheduleStore.payLateFee(c, (int) value("SELECT id FROM late_fees"), due.plusDays(20));
        oldFee("2026-11-01", 5, 5);
        oldFee("2026-12-01", 8, 0);

        ScheduleStore.refreshLateFees(c, due.plusDays(90));
        ScheduleStore.refreshLateFees(c, due.plusDays(90));

        assertEquals(30, value("SELECT SUM(amount) FROM late_fees"));
        assertEquals(17, value("SELECT SUM(amount) FROM late_fees WHERE installment_seq IS NOT NULL"));
        assertEquals(18, value("SELECT SUM(paid_amount) FROM late_fees"));
        assertEquals(13, value("SELECT paid_amount FROM late_fees WHERE installment_seq=1"));
        assertEquals(5, value("SELECT paid_amount FROM late_fees WHERE end_date_snapshot='2026-11-01'"));
        assertEquals(0, value("SELECT COUNT(*) FROM late_fees WHERE amount < paid_amount"));
    }

    private void oldFee(String date, double amount, double paid) throws SQLException {
        run("INSERT INTO late_fees(member_id, subscription_id, end_date_snapshot, days_late, amount, paid, "
                + "calculated_date, paid_amount) VALUES (1, 1, '" + date + "', 40, " + amount + ", "
                + (paid >= amount ? 1 : 0) + ", '" + date + "', " + paid + ")");
    }

    private void run(String sql) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }

    private double value(String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getDouble(1);
        }
    }
}
