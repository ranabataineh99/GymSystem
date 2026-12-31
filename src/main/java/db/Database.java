package db;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

public class Database {
    private static final String URL = "jdbc:sqlite:gym.db";

    public static Connection connect() throws SQLException {
        Connection conn = DriverManager.getConnection(URL);
        try (Statement st = conn.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
            st.execute("PRAGMA busy_timeout = 5000");
        }
        return conn;
    }

    public static void init() {
        try (Connection conn = connect()) {
            init(conn);
        } catch (SQLException e) {
            throw new RuntimeException("Failed to initialize database", e);
        }
    }

    /** Creates missing tables and columns; existing rows are kept. */
    public static void init(Connection conn) throws SQLException {
        try (Statement st = conn.createStatement()) {
            st.execute("""
                CREATE TABLE IF NOT EXISTS members (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    age INTEGER NOT NULL,
                    email TEXT UNIQUE,
                    phone TEXT
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS plans (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    price REAL NOT NULL,
                    duration_months INTEGER NOT NULL
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS subscriptions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    member_id INTEGER NOT NULL,
                    plan_id INTEGER NOT NULL,
                    start_date TEXT NOT NULL,
                    end_date TEXT NOT NULL,
                    base_price REAL NOT NULL DEFAULT 0,
                    discount_percent INTEGER NOT NULL DEFAULT 0,
                    discount_type TEXT NOT NULL DEFAULT 'None',
                    final_price REAL NOT NULL DEFAULT 0,
                    amount_paid REAL NOT NULL DEFAULT 0,
                    cancelled INTEGER NOT NULL DEFAULT 0,
                    cancellation_date TEXT,
                    refund_amount REAL NOT NULL DEFAULT 0,
                    FOREIGN KEY (member_id) REFERENCES members(id),
                    FOREIGN KEY (plan_id) REFERENCES plans(id)
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS payments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    member_id INTEGER,
                    subscription_id INTEGER,
                    amount REAL NOT NULL,
                    date TEXT NOT NULL,
                    note TEXT DEFAULT '',
                    FOREIGN KEY (member_id) REFERENCES members(id),
                    FOREIGN KEY (subscription_id) REFERENCES subscriptions(id)
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS attendance (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    member_id INTEGER NOT NULL,
                    check_in_date TEXT NOT NULL,
                    FOREIGN KEY (member_id) REFERENCES members(id),
                    UNIQUE(member_id, check_in_date)
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS late_fees (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    member_id INTEGER NOT NULL,
                    subscription_id INTEGER NOT NULL,
                    end_date_snapshot TEXT NOT NULL,
                    days_late INTEGER NOT NULL,
                    amount REAL NOT NULL,
                    paid INTEGER NOT NULL DEFAULT 0,
                    calculated_date TEXT NOT NULL,
                    paid_date TEXT,
                    FOREIGN KEY (member_id) REFERENCES members(id),
                    FOREIGN KEY (subscription_id) REFERENCES subscriptions(id),
                    UNIQUE(subscription_id, end_date_snapshot)
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS cancellations (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    member_id INTEGER NOT NULL,
                    subscription_id INTEGER NOT NULL UNIQUE,
                    original_payment_id INTEGER,
                    amount_paid REAL NOT NULL,
                    refund_amount REAL NOT NULL,
                    reason TEXT NOT NULL,
                    cancelled_date TEXT NOT NULL,
                    FOREIGN KEY (member_id) REFERENCES members(id),
                    FOREIGN KEY (subscription_id) REFERENCES subscriptions(id),
                    FOREIGN KEY (original_payment_id) REFERENCES payments(id)
                )
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS promotions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    name TEXT NOT NULL,
                    description TEXT DEFAULT '',
                    type TEXT NOT NULL,
                    value REAL NOT NULL,
                    start_date TEXT NOT NULL,
                    end_date TEXT NOT NULL,
                    active INTEGER NOT NULL DEFAULT 1
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS subscription_discounts (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    subscription_id INTEGER NOT NULL UNIQUE REFERENCES subscriptions(id),
                    promotion_id INTEGER REFERENCES promotions(id),
                    source TEXT NOT NULL,
                    name TEXT NOT NULL,
                    type TEXT NOT NULL,
                    value REAL NOT NULL,
                    amount REAL NOT NULL
                )
            """);
            st.execute("""
                CREATE TABLE IF NOT EXISTS student_declarations (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    member_id INTEGER NOT NULL REFERENCES members(id),
                    subscription_id INTEGER NOT NULL REFERENCES subscriptions(id),
                    student_type TEXT NOT NULL,
                    status TEXT NOT NULL,
                    declared_at TEXT NOT NULL
                )
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS payment_allocations (
                    payment_id INTEGER NOT NULL REFERENCES payments(id),
                    subscription_id INTEGER NOT NULL,
                    installment_seq INTEGER NOT NULL,
                    amount REAL NOT NULL,
                    PRIMARY KEY (payment_id, installment_seq)
                )
            """);

            st.execute("""
                CREATE TABLE IF NOT EXISTS sms_notifications (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    subscription_id INTEGER NOT NULL,
                    end_date TEXT NOT NULL,
                    stage INTEGER NOT NULL,
                    phone TEXT,
                    status TEXT NOT NULL,
                    attempts INTEGER NOT NULL,
                    sent_at TEXT NOT NULL,
                    error TEXT,
                    UNIQUE(subscription_id, end_date, stage)
                )
            """);

            // Safe migrations for older gym.db files
            addColumnIfMissing(st, "subscriptions", "base_price", "REAL NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "subscriptions", "discount_percent", "INTEGER NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "subscriptions", "discount_type", "TEXT NOT NULL DEFAULT 'None'");
            addColumnIfMissing(st, "subscriptions", "final_price", "REAL NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "subscriptions", "amount_paid", "REAL NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "subscriptions", "cancellation_date", "TEXT");
            addColumnIfMissing(st, "subscriptions", "refund_amount", "REAL NOT NULL DEFAULT 0");
            addColumnIfMissing(st, "payments", "subscription_id", "INTEGER");
            addColumnIfMissing(st, "payments", "note", "TEXT DEFAULT ''");
            addColumnIfMissing(st, "members", "deleted", "INTEGER NOT NULL DEFAULT 0");

            // Payment schedules. Old subscriptions keep NULL (no schedule, no retroactive fees).
            addColumnIfMissing(st, "subscriptions", "payment_frequency", "TEXT");
            addColumnIfMissing(st, "subscriptions", "first_due_date", "TEXT");
            st.execute("""
                CREATE TABLE IF NOT EXISTS installments (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    subscription_id INTEGER NOT NULL,
                    seq INTEGER NOT NULL,
                    due_date TEXT NOT NULL,
                    amount REAL NOT NULL,
                    FOREIGN KEY (subscription_id) REFERENCES subscriptions(id),
                    UNIQUE(subscription_id, seq)
                )
            """);
            addColumnIfMissing(st, "late_fees", "installment_seq", "INTEGER");
            addColumnIfMissing(st, "late_fees", "paid_amount", "REAL NOT NULL DEFAULT 0");
            st.execute("UPDATE late_fees SET paid_amount = amount WHERE paid = 1 AND paid_amount = 0");
            st.execute("""
                CREATE TABLE IF NOT EXISTS notification_dismissals (
                    subscription_id INTEGER NOT NULL,
                    end_date TEXT NOT NULL,
                    PRIMARY KEY (subscription_id, end_date)
                )
            """);
        }
    }

    private static void addColumnIfMissing(Statement st, String table, String column, String definition) {
        try {
            st.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
        } catch (SQLException ignored) {
            // Column already exists
        }
    }
}