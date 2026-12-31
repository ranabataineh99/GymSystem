package db;

import java.sql.*;

/** R11: the database is the only source of truth for payments. */
public class PaymentStore {
    private static final String PAID = "COALESCE((SELECT SUM(amount) FROM payments WHERE subscription_id = s.id AND note != 'Late fee payment'), 0)";
    private static final String DUE = "COALESCE(NULLIF(s.final_price, 0), p.price)";
    private static final String FROM = " FROM subscriptions s JOIN plans p ON p.id = s.plan_id WHERE s.id = ?";

    /**
     * Links the payments of one subscription to its installments, by payment date then id (the same order as the schedule),
     * filling the oldest installment first. One payment can cover parts of several installments.
     */
    public static void link(Connection c, int subscriptionId) throws SQLException {
        String[] sql = {
                "DELETE FROM payment_allocations WHERE subscription_id = ?",
                // Each payment and installment is a range on a running total; the overlap is the link
                """
                INSERT INTO payment_allocations(payment_id, subscription_id, installment_seq, amount)
                WITH p AS (SELECT id, CAST(ROUND(amount * 100) AS INTEGER) AS cents,
                                  SUM(CAST(ROUND(amount * 100) AS INTEGER)) OVER (ORDER BY date, id) AS upto
                           FROM payments WHERE subscription_id = ?1 AND COALESCE(note, '') != 'Late fee payment'),
                     i AS (SELECT seq, CAST(ROUND(amount * 100) AS INTEGER) AS cents,
                                  SUM(CAST(ROUND(amount * 100) AS INTEGER)) OVER (ORDER BY seq) AS upto
                           FROM installments WHERE subscription_id = ?1)
                SELECT p.id, ?1, i.seq, (MIN(p.upto, i.upto) - MAX(p.upto - p.cents, i.upto - i.cents)) / 100.0
                FROM p JOIN i ON MIN(p.upto, i.upto) > MAX(p.upto - p.cents, i.upto - i.cents)
                """};
        for (String q : sql) {
            try (PreparedStatement ps = c.prepareStatement(q)) {
                ps.setInt(1, subscriptionId);
                ps.executeUpdate();
            }
        }
    }

    /** Fills the links for payments recorded before links existed. */
    public static void linkAll(Connection c) throws SQLException {
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT DISTINCT subscription_id FROM installments")) {
            while (rs.next()) link(c, rs.getInt(1));
        }
    }

    /**
     * Everything a member still owes: unpaid prices of subscriptions that were not cancelled (expired ones
     * included) and unpaid late fees.
     */
    public static double outstanding(Connection c, int memberId) throws SQLException {
        String sql = "SELECT ROUND("
                + "COALESCE((SELECT SUM(MAX(0, " + DUE + " - " + PAID + ")) FROM subscriptions s "
                + "JOIN plans p ON p.id = s.plan_id WHERE s.member_id = ?1 AND s.cancelled = 0), 0) + "
                + "COALESCE((SELECT SUM(MAX(0, amount - paid_amount)) FROM late_fees WHERE member_id = ?1), 0), 2)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, memberId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getDouble(1) : 0;
            }
        }
    }

    /** The initial payment of a new subscription. The caller manages the transaction. */
    public static void recordInitial(Connection c, int subscriptionId, double amount, String date) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO payments(member_id, subscription_id, amount, date, note) "
                        + "SELECT member_id, id, ?, ?, 'Initial payment' FROM subscriptions WHERE id = ?")) {
            ps.setDouble(1, amount);
            ps.setString(2, date);
            ps.setInt(3, subscriptionId);
            if (ps.executeUpdate() != 1) throw new IllegalArgumentException("Subscription not found");
        }
        try (PreparedStatement ps = c.prepareStatement("UPDATE subscriptions SET amount_paid = ? WHERE id = ?")) {
            ps.setDouble(1, amount);
            ps.setInt(2, subscriptionId);
            ps.executeUpdate();
        }
        link(c, subscriptionId);
    }

    /** Records one payment and returns the remaining balance. */
    public static double record(Connection c, int subscriptionId, double amount, String date, String note) throws SQLException {
        double value = Math.round(amount * 100) / 100.0;
        if (!Double.isFinite(amount) || value <= 0) throw new IllegalArgumentException("Payment amount must be greater than zero");
        if (note.equalsIgnoreCase("Late fee payment")) throw new IllegalArgumentException("This note is reserved for late fees");

        try (PreparedStatement ps = c.prepareStatement(
                "SELECT date FROM payments WHERE subscription_id = ? AND note = 'Initial payment'")) {
            ps.setInt(1, subscriptionId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next() && date.compareTo(rs.getString(1)) < 0) {
                    throw new IllegalArgumentException("Payment date cannot be before the initial payment (" + rs.getString(1) + ")");
                }
            }
        }

        c.setAutoCommit(false);
        try {
            // Check and insert in ONE statement, so two requests cannot both pass the balance check
            try (PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO payments(member_id, subscription_id, amount, date, note) SELECT s.member_id, s.id, ?, ?, ?"
                            + FROM + " AND s.cancelled = 0 AND ROUND(" + PAID + " + ?, 2) <= ROUND(" + DUE + ", 2)")) {
                ps.setDouble(1, value);
                ps.setString(2, date);
                ps.setString(3, note);
                ps.setInt(4, subscriptionId);
                ps.setDouble(5, value);
                if (ps.executeUpdate() != 1) {
                    throw new IllegalArgumentException("Payment rejected: subscription not found, cancelled, or amount exceeds the remaining balance");
                }
            }
            try (PreparedStatement ps = c.prepareStatement("UPDATE subscriptions SET amount_paid = COALESCE(amount_paid, 0) + ? WHERE id = ?")) {
                ps.setDouble(1, value);
                ps.setInt(2, subscriptionId);
                ps.executeUpdate();
            }
            double remaining;
            try (PreparedStatement ps = c.prepareStatement("SELECT ROUND(" + DUE + " - " + PAID + ", 2)" + FROM)) {
                ps.setInt(1, subscriptionId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    remaining = rs.getDouble(1);
                }
            }
            link(c, subscriptionId);
            c.commit();
            return remaining;
        } catch (Exception e) {
            c.rollback();
            throw e;
        } finally {
            c.setAutoCommit(true);
        }
    }
}
