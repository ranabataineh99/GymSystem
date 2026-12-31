package db;

import model.Installment;
import model.Payment;
import service.LateFeeService;
import service.PaymentService;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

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
        PaymentStore.link(c, subId); // payments made before the schedule existed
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
                "SELECT amount, date FROM payments WHERE subscription_id=? AND COALESCE(note, '') != 'Late fee payment' ORDER BY date, id")) {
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
            trimOldFees(c); // first, so the budget below counts the reduced amounts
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
                // The 30 JOD cap covers all fees of the subscription together. Money already paid on
                // fees (and old fees with no installment) is counted first, then the oldest installments.
                Map<String, Double> paid = new HashMap<>();
                double budget = LateFeeService.MAX_FEE;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT end_date_snapshot, installment_seq, amount, paid_amount FROM late_fees WHERE subscription_id=?")) {
                    ps.setInt(1, sub.id());
                    try (ResultSet rs = ps.executeQuery()) {
                        while (rs.next()) {
                            boolean scheduled = rs.getObject("installment_seq") != null;
                            budget -= rs.getDouble(scheduled ? "paid_amount" : "amount");
                            if (scheduled) paid.put(rs.getString("end_date_snapshot"), rs.getDouble("paid_amount"));
                        }
                    }
                }
                budget = Math.max(0, budget);
                for (PaymentService.InstallmentState state : states(c, sub.id(), sub.asOf())) {
                    LocalDate due = state.installment().dueDate();
                    int days = LATE_FEES.daysLate(due, state.paidOn(), sub.asOf());
                    double already = paid.getOrDefault(due.toString(), 0.0);
                    double extra = Math.min(Math.max(0, LATE_FEES.calculateLateFee(days) - already), budget);
                    budget -= extra;
                    if (already + extra > 0) {
                        upsertFee(c, sub.memberId(), sub.id(), state.installment(), days, already + extra, today);
                    } else {
                        // nothing owed: not late, settled in time, or the cap is used up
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

    /**
     * Old fees have no installment, so they are never recalculated. This lowers their unpaid part
     * until the subscription is within the cap, keeping the oldest first. Paid money is never changed.
     */
    private static void trimOldFees(Connection c) throws SQLException {
        record Fee(int id, int subId, double amount, double paid) {
        }
        List<Fee> fees = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT id, subscription_id, amount, paid_amount FROM late_fees "
                     + "WHERE installment_seq IS NULL ORDER BY subscription_id, end_date_snapshot, id")) {
            while (rs.next()) {
                fees.add(new Fee(rs.getInt(1), rs.getInt(2), rs.getDouble(3), rs.getDouble(4)));
            }
        }
        Map<Integer, Double> room = new HashMap<>(); // what is left under the cap, per subscription
        for (Fee f : fees) {
            double left = room.containsKey(f.subId()) ? room.get(f.subId())
                    : Math.max(0, LateFeeService.MAX_FEE - totalPaid(c, f.subId()));
            double unpaid = Math.max(0, f.amount() - f.paid());
            double keep = Math.min(unpaid, left);
            room.put(f.subId(), left - keep);
            if (keep == unpaid) continue;

            double amount = f.paid() + keep;
            String sql = amount == 0
                    ? "DELETE FROM late_fees WHERE id=?"
                    : "UPDATE late_fees SET amount=?, paid=? WHERE id=?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                if (amount == 0) {
                    ps.setInt(1, f.id());
                } else {
                    ps.setDouble(1, amount);
                    ps.setInt(2, keep == 0 ? 1 : 0);
                    ps.setInt(3, f.id());
                }
                ps.executeUpdate();
            }
        }
    }

    private static double totalPaid(Connection c, int subId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COALESCE(SUM(paid_amount), 0) FROM late_fees WHERE subscription_id=?")) {
            ps.setInt(1, subId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0;
            }
        }
    }

    /** The fee charged on one installment after the subscription cap. */
    public static double fee(Connection c, int subId, int seq) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COALESCE(SUM(amount), 0) FROM late_fees WHERE subscription_id=? AND installment_seq=?")) {
            ps.setInt(1, subId);
            ps.setInt(2, seq);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0;
            }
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
