package db;

import java.sql.*;

/** R11: the database is the only source of truth for payments. */
public class PaymentStore {
    private static final String PAID = "COALESCE((SELECT SUM(amount) FROM payments WHERE subscription_id = s.id AND note != 'Late fee payment'), 0)";
    private static final String DUE = "COALESCE(NULLIF(s.final_price, 0), p.price)";
    private static final String FROM = " FROM subscriptions s JOIN plans p ON p.id = s.plan_id WHERE s.id = ?";

    /** Records one payment and returns the remaining balance. */
    public static double record(Connection c, int subscriptionId, double amount, String date, String note) throws SQLException {
        double value = Math.round(amount * 100) / 100.0;
        if (!Double.isFinite(amount) || value <= 0) throw new IllegalArgumentException("Payment amount must be greater than zero");
        if (note.equalsIgnoreCase("Late fee payment")) throw new IllegalArgumentException("This note is reserved for late fees");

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
