package service;

import db.Database;
import db.ScheduleStore;
import org.junit.jupiter.api.*;
import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class LateFeeAndSmsTest {
    private Connection c;
    private Statement st;
    private final LocalDate start = LocalDate.of(2027, 1, 1);

    @BeforeEach
    void setUp() throws SQLException {
        c = DriverManager.getConnection("jdbc:sqlite::memory:");
        st = c.createStatement();
        Database.init(c);
        st.execute("INSERT INTO members(name, age, phone) VALUES ('Ahmad', 20, '0791234567')");
        st.execute("INSERT INTO plans(name, price, duration_months) VALUES ('P', 90, 3)");
        st.execute("INSERT INTO subscriptions(member_id, plan_id, start_date, end_date, final_price) "
                + "VALUES (1, 1, '2027-01-01', '2027-01-20', 90)");
    }

    @AfterEach
    void close() throws SQLException {
        c.close();
    }

    private double number(String sql) throws SQLException {
        try (ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getDouble(1);
        }
    }

    @Test
    void capCoversTheWholeSubscriptionEvenAfterPayingAFee() throws SQLException {
        ScheduleStore.save(c, 1, PaymentService.Frequency.MONTHLY,
                new PaymentService().buildSchedule(90, 3, PaymentService.Frequency.MONTHLY, start));
        ScheduleStore.refreshLateFees(c, start.plusDays(17));
        assertEquals(10, number("SELECT SUM(amount) FROM late_fees"));
        ScheduleStore.payLateFee(c, (int) number("SELECT id FROM late_fees"), start.plusDays(17));
        ScheduleStore.refreshLateFees(c, start.plusYears(1));
        ScheduleStore.refreshLateFees(c, start.plusYears(1));
        assertEquals(30, number("SELECT SUM(amount) FROM late_fees"));
    }

    @Test
    void smsStagesAreSentOnceAndFailuresAreRetried() throws SQLException {
        List<String> sent = new ArrayList<>();
        boolean[] fail = {true};
        SmsSender fake = new SmsSender() {
            public boolean isConfigured() { return true; }
            public void send(String phone, String text) {
                if (fail[0]) throw new IllegalStateException("network");
                sent.add(phone);
            }
        };
        ExpirySmsService sms = new ExpirySmsService(fake);
        assertEquals(0, sms.run(c, LocalDate.of(2027, 1, 12)));
        assertEquals(0, sms.run(c, LocalDate.of(2027, 1, 13)));
        fail[0] = false;
        assertEquals(1, sms.run(c, LocalDate.of(2027, 1, 13)));
        assertEquals(0, sms.run(c, LocalDate.of(2027, 1, 14)));
        assertEquals(1, sms.run(c, LocalDate.of(2027, 1, 19)));
        assertEquals(0, sms.run(c, LocalDate.of(2027, 1, 19)));
        assertEquals(List.of("+962791234567", "+962791234567"), sent);
    }

    @Test
    void failedMessageIsTriedThreeTimesOnly() throws SQLException {
        int[] calls = {0};
        ExpirySmsService sms = new ExpirySmsService(new SmsSender() {
            public boolean isConfigured() { return true; }
            public void send(String p, String t) { calls[0]++; throw new IllegalStateException("network"); }
        });
        for (int i = 0; i < 6; i++) sms.run(c, LocalDate.of(2027, 1, 13));
        assertEquals(3, calls[0]);
        assertEquals(3, number("SELECT attempts FROM sms_notifications"));
    }

    @Test
    void cancelledSubscriptionAndMissingProviderSendNothing() throws SQLException {
        assertEquals(0, new ExpirySmsService(new SmsSender() {
            public boolean isConfigured() { return false; }
            public void send(String p, String t) { fail(); }
        }).run(c, LocalDate.of(2027, 1, 13)));
        st.execute("UPDATE subscriptions SET cancelled = 1");
        assertEquals(0, new ExpirySmsService(new SmsSender() {
            public boolean isConfigured() { return true; }
            public void send(String p, String t) { fail(); }
        }).run(c, LocalDate.of(2027, 1, 13)));
        assertEquals(0, number("SELECT COUNT(*) FROM sms_notifications"));
    }
}
