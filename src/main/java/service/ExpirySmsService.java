package service;

import java.sql.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** Sends the two expiry SMS: 7 days and 1 day before a subscription ends. */
public class ExpirySmsService {
    private static final int MAX_ATTEMPTS = 3;
    private final SmsSender sender;

    public ExpirySmsService(SmsSender sender) {
        this.sender = sender;
    }

    private record Due(int subId, String name, String phone, LocalDate end, int stage) {}

    /** Safe to run often: a SENT stage is never sent again. Returns how many were sent. */
    public synchronized int run(Connection c, LocalDate today) throws SQLException {
        if (!sender.isConfigured()) return 0; // nothing is recorded as sent without a provider
        List<Due> due = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("""
                     SELECT s.id, m.name, COALESCE(m.phone, ''), s.end_date
                     FROM subscriptions s JOIN members m ON m.id = s.member_id
                     WHERE s.cancelled = 0 AND m.deleted = 0 AND NOT EXISTS (
                         SELECT 1 FROM subscriptions n WHERE n.member_id = s.member_id
                         AND n.cancelled = 0 AND n.end_date > s.end_date)
                     """)) {
            while (rs.next()) {
                LocalDate end = LocalDate.parse(rs.getString(4));
                long days = ChronoUnit.DAYS.between(today, end);
                // The range lets a message still go out if the app was off on the exact day
                if (days >= 1 && days <= 7) {
                    due.add(new Due(rs.getInt(1), rs.getString(2), rs.getString(3), end, days == 1 ? 1 : 7));
                }
            }
        }
        int sent = 0;
        for (Due d : due) {
            if (alreadyHandled(c, d)) continue;
            String error = null;
            try {
                sender.send(internationalPhone(d.phone()), message(d.name(), d.end()));
                sent++;
            } catch (Exception e) {
                error = e.getMessage() == null ? e.toString() : e.getMessage();
            }
            record(c, d, error);
        }
        return sent;
    }

    public static String message(String name, LocalDate end) {
        return "مرحبًا " + name + "، نود إعلامك بأن اشتراكك في النادي سينتهي بتاريخ " + end
                + ". يسعدنا تجديد اشتراكك والاستمرار معنا. شكرًا لثقتك بنا.";
    }

    /** Jordanian mobile numbers (07XXXXXXXX) get the +962 prefix. */
    public static String internationalPhone(String phone) {
        String p = phone == null ? "" : phone.replaceAll("[\\s-]", "");
        if (p.startsWith("00")) p = "+" + p.substring(2);
        if (p.matches("07\\d{8}")) p = "+962" + p.substring(1);
        if (!p.matches("\\+\\d{8,15}")) throw new IllegalArgumentException("Invalid phone number: " + phone);
        return p;
    }

    private boolean alreadyHandled(Connection c, Due d) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT status, attempts FROM sms_notifications WHERE subscription_id=? AND end_date=? AND stage=?")) {
            ps.setInt(1, d.subId());
            ps.setString(2, d.end().toString());
            ps.setInt(3, d.stage());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && ("SENT".equals(rs.getString(1)) || rs.getInt(2) >= MAX_ATTEMPTS);
            }
        }
    }

    private void record(Connection c, Due d, String error) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO sms_notifications(subscription_id, end_date, stage, phone, status, attempts, sent_at, error)
                VALUES (?, ?, ?, ?, ?, 1, datetime('now', 'localtime'), ?)
                ON CONFLICT(subscription_id, end_date, stage) DO UPDATE SET phone = excluded.phone,
                    status = excluded.status, attempts = attempts + 1, sent_at = excluded.sent_at, error = excluded.error
                """)) {
            ps.setInt(1, d.subId());
            ps.setString(2, d.end().toString());
            ps.setInt(3, d.stage());
            ps.setString(4, d.phone());
            ps.setString(5, error == null ? "SENT" : "FAILED");
            ps.setString(6, error);
            ps.executeUpdate();
        }
    }
}
