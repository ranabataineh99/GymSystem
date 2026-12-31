package service;

import db.Database;
import db.PaymentStore;
import db.ScheduleStore;
import model.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.*;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Debts stay after a subscription ends")
class ExpiryDebtTest {

    @Test
    @DisplayName("Sign up, pay the first 5%, let it expire: debt and fees remain and block deletion")
    void expiredMemberKeepsDebt() throws SQLException {
        LocalDate start = LocalDate.of(2027, 1, 1);
        LocalDate after = LocalDate.of(2027, 6, 1);
        try (Connection c = DriverManager.getConnection("jdbc:sqlite::memory:")) {
            Database.init(c);
            run(c, "INSERT INTO members(name, age) VALUES ('Ahmad', 22)");
            run(c, "INSERT INTO plans(name, price, duration_months) VALUES ('Three', 100, 3)");
            run(c, "INSERT INTO subscriptions(member_id, plan_id, start_date, end_date, final_price) "
                    + "VALUES (1, 1, '2027-01-01', '2027-04-01', 75)");
            PaymentService payments = new PaymentService();
            var schedule = payments.buildAutoSchedule(75, 3, start, start.plusMonths(3), start);
            ScheduleStore.save(c, 1, payments.frequencyFor(3), schedule);
            PaymentStore.recordInitial(c, 1, 3.75, start.toString());

            ScheduleStore.refreshLateFees(c, after);

            assertEquals(101.25, PaymentStore.outstanding(c, 1), 0.001); // 71.25 + 30 fees
            MemberDeletionService deletion = new MemberDeletionService();
            Member member = new Member("Ahmad", 22);
            assertThrows(IllegalStateException.class, () -> deletion.deleteMember(member, false, 101.25));

            PaymentStore.record(c, 1, 71.25, after.toString(), "Subscription payment"); // allowed after expiry
            assertEquals(30, PaymentStore.outstanding(c, 1), 0.001);

            run(c, "UPDATE late_fees SET paid=1, paid_amount=amount");
            assertEquals(0, PaymentStore.outstanding(c, 1), 0.001);
            assertDoesNotThrow(() -> deletion.deleteMember(member, false, 0));
        }
    }

    private void run(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }
}
