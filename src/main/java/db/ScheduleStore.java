package db;

import model.Installment;
import model.Payment;
import service.LateFeeService;
import service.PaymentService;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Stores payment schedules and keeps late fees up to date.
 * Paid amounts are never stored per installment: they are derived from the payments table.
 */
public class ScheduleStore {
    private static final PaymentService PAYMENTS = new PaymentService();
    private static final LateFeeService LATE_FEES = new LateFeeService();

    /** Saves the schedule of one subscription. The caller manages the transaction. */
    public static void save(Connection c, int subId, PaymentService.Frequency frequency,
                            List<Installment> schedule) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE subscriptions SET payment_frequency=?, first_due_date=? WHERE id=?")) {
            ps.setString(1, frequency.name());
            ps.setString(2, schedule.get(0).dueDate().toString());
            ps.setInt(3, subId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO installments(subscription_id, seq, due_date, amount) VALUES (?, ?, ?, ?)")) {
            for (Installment i : schedule) {
                ps.setInt(1, subId);
                ps.setInt(2, i.seq());
                ps.setString(3, i.dueDate().toString());
                ps.setDouble(4, i.amount());
                ps.executeUpdate();
            }
        }
    }

    /** Installments of a subscription with their status; empty if no schedule was set. */
    public static List<PaymentService.InstallmentState> states(Connection c, int subId, LocalDate today)
            throws SQLException {
        List<Installment> schedule = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT seq, due_date, amount FROM installments WHERE subscription_id=? ORDER BY seq")) {
            ps.setInt(1, subId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    schedule.add(new Installment(rs.getInt(1), LocalDate.parse(rs.getString(2)), rs.getDouble(3)));
                }
            }
        }
        List<Payment> payments = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT amount, date FROM payments WHERE subscription_id=? AND COALESCE(note, '') != 'Late fee payment'")) {
            ps.setInt(1, subId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    payments.add(new Payment(subId, rs.getDouble(1), LocalDate.parse(rs.getString(2))));
                }
            }
        }
        return PAYMENTS.allocate(schedule, payments, today);
    }

    /**
     * Recalculates the late fee of every installment. Safe to call any number of times:
     * there is at most one fee row per subscription and due date.
     */
    public static void refreshLateFees(Connection c, LocalDate today) throws SQLException {
        record Sub(int id, int memberId, LocalDate asOf) {
        }
        boolean previous = c.getAutoCommit();
        c.setAutoCommit(false);
        try {
            List<Sub> subs = new ArrayList<>();
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT id, member_id, cancelled, cancellation_date FROM subscriptions "
                         + "WHERE payment_frequency IS NOT NULL")) {
                while (rs.next()) {
                    LocalDate asOf = today;
                    String cancelledOn = rs.getString("cancellation_date");
                    // A cancelled subscription stops accruing fees on its cancellation date
                    if (rs.getInt("cancelled") == 1 && cancelledOn != null
                            && LocalDate.parse(cancelledOn).isBefore(today)) {
                        asOf = LocalDate.parse(cancelledOn);
                    }
                    subs.add(new Sub(rs.getInt("id"), rs.getInt("member_id"), asOf));
                }
            }
            for (Sub sub : subs) {
                for (PaymentService.InstallmentState state : states(c, sub.id(), sub.asOf())) {
                    LocalDate due = state.installment().dueDate();
                    int days = LATE_FEES.daysLate(due, state.paidOn(), sub.asOf());
                    double fee = LATE_FEES.calculateLateFee(days);
                    if (fee > 0) {
                        upsertFee(c, sub.memberId(), sub.id(), state.installment(), days, fee, today);
                    } else {
                        // e.g. a payment entered afterwards with its real (earlier) date
                        try (PreparedStatement ps = c.prepareStatement(
                                "DELETE FROM late_fees WHERE subscription_id=? AND end_date_snapshot=? "
                                        + "AND installment_seq IS NOT NULL AND paid_amount=0")) {
                            ps.setInt(1, sub.id());
                            ps.setString(2, due.toString());
                            ps.executeUpdate();
                        }
                    }
                }
            }
            c.commit();
        } catch (Exception e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(previous);
        }
    }

    /** end_date_snapshot holds the installment due date for scheduled fees. */
    private static void upsertFee(Connection c, int memberId, int subId, Installment i, int days,
                                  double fee, LocalDate today) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
            INSERT INTO late_fees(member_id, subscription_id, end_date_snapshot, days_late, amount, paid,
                                  calculated_date, installment_seq, paid_amount)
            VALUES (?, ?, ?, ?, ?, 0, ?, ?, 0)
            ON CONFLICT(subscription_id, end_date_snapshot) DO UPDATE SET
                days_late = excluded.days_late,
                amount = MAX(excluded.amount, late_fees.paid_amount),
                paid = CASE WHEN late_fees.paid_amount >= MAX(excluded.amount, late_fees.paid_amount) THEN 1 ELSE 0 END,
                calculated_date = excluded.calculated_date
            WHERE late_fees.installment_seq IS NOT NULL
        """)) {
            ps.setInt(1, memberId);
            ps.setInt(2, subId);
            ps.setString(3, i.dueDate().toString());
            ps.setInt(4, days);
            ps.setDouble(5, fee);
            ps.setString(6, today.toString());
            ps.setInt(7, i.seq());
            ps.executeUpdate();
        }
    }

    /** Pays whatever is still owed on one fee and records it as a payment. Returns that amount. */
    public static double payLateFee(Connection c, int feeId, LocalDate today) throws SQLException {
        refreshLateFees(c, today);
        c.setAutoCommit(false);
        try {
            int memberId;
            int subId;
            double owed;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT member_id, subscription_id, ROUND(amount - paid_amount, 2) FROM late_fees WHERE id=?")) {
                ps.setInt(1, feeId);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) throw new IllegalArgumentException("Late fee record not found");
                    memberId = rs.getInt(1);
                    subId = rs.getInt(2);
                    owed = rs.getDouble(3);
                }
            }
            // The condition makes a double click harmless
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE late_fees SET paid=1, paid_amount=amount, paid_date=? WHERE id=? AND amount > paid_amount")) {
                ps.setString(1, today.toString());
                ps.setInt(2, feeId);
                if (ps.executeUpdate() != 1) throw new IllegalArgumentException("Late fee is already paid");
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO payments(member_id, subscription_id, amount, date, note) VALUES (?, ?, ?, ?, 'Late fee payment')")) {
                ps.setInt(1, memberId);
                ps.setInt(2, subId);
                ps.setDouble(3, owed);
                ps.setString(4, today.toString());
                ps.executeUpdate();
            }
            c.commit();
            return owed;
        } catch (Exception e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(true);
        }
    }
}
