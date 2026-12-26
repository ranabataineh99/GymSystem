import db.Database;
import io.javalin.Javalin;
import io.javalin.http.staticfiles.Location;
import model.Member;
import model.Payment;
import model.Plan;
import model.Subscription;
import service.*;

import java.sql.*;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

public class Main {
    @SuppressWarnings("unchecked")
    public static void main(String[] args) {
        Database.init();

        MemberUpdateService memberUpdateService = new MemberUpdateService();
        MemberDeletionService memberDeletionService = new MemberDeletionService();
        MemberSearchService memberSearchService = new MemberSearchService();
        PlanService planService = new PlanService();
        EnrollmentService enrollmentService = new EnrollmentService();
        SubscriptionService subscriptionService = new SubscriptionService();
        CancellationService cancellationService = new CancellationService();
        PaymentService paymentService = new PaymentService();
        DiscountService discountService = new DiscountService();
        LateFeeService lateFeeService = new LateFeeService();
        AttendanceService attendanceService = new AttendanceService();
        NotificationService notificationService = new NotificationService();
        ReportService reportService = new ReportService();

        Javalin app = Javalin.create(config ->
                config.staticFiles.add("/public", Location.CLASSPATH)
        ).start(8081);

        // ===== MEMBERS: Req #1, #2, #3, #4, #5, #19 =====
        app.get("/api/members", ctx -> {
            String q = ctx.queryParam("q");
            List<Map<String, Object>> list = new ArrayList<>();
            List<Member> allMembers = new ArrayList<>();

            try (Connection c = Database.connect();
                 Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT * FROM members ORDER BY id DESC")) {
                while (rs.next()) {
                    String name = rs.getString("name");
                    int age = rs.getInt("age");
                    allMembers.add(new Member(name, age));
                    list.add(Map.of(
                            "id", rs.getInt("id"),
                            "name", name,
                            "age", age,
                            "email", Objects.toString(rs.getString("email"), ""),
                            "phone", Objects.toString(rs.getString("phone"), "")
                    ));
                }
            }
            if (q != null && !q.isEmpty()) {
                try {
                    List<Member> matched = memberSearchService.searchByName(allMembers, q);
                    Set<String> allowed = new HashSet<>();
                    for (Member m : matched) allowed.add(m.getName() + "|" + m.getAge());
                    list.removeIf(row -> !allowed.contains(row.get("name") + "|" + row.get("age")));
                } catch (Exception e) {
                    ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
                    return;
                }
            }
            ctx.json(list);
        });

        app.post("/api/members", ctx -> {
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            String name = Objects.toString(body.get("name"), "").trim();
            int age = Integer.parseInt(Objects.toString(body.get("age"), "0"));
            String email = Objects.toString(body.get("email"), "").trim();
            String phone = Objects.toString(body.get("phone"), "").trim();

            try {
                if (name.isEmpty()) throw new IllegalArgumentException("Name is required");
                if (age < 16 || age > 70) throw new IllegalArgumentException("Age must be between 16 and 70");
                if (!email.isEmpty() && !email.contains("@")) throw new IllegalArgumentException("Email must contain @");
                if (!phone.isEmpty() && !phone.matches("\\d{10}")) throw new IllegalArgumentException("Phone must be exactly 10 digits");

                try (Connection c = Database.connect();
                     PreparedStatement ps = c.prepareStatement(
                             "INSERT INTO members(name, age, email, phone) VALUES (?, ?, ?, ?)")) {
                    ps.setString(1, name);
                    ps.setInt(2, age);
                    ps.setString(3, email.isEmpty() ? null : email);
                    ps.setString(4, phone.isEmpty() ? null : phone);
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", "Registration successful"));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        app.put("/api/members/{id}", ctx -> {
            int id = Integer.parseInt(ctx.pathParam("id"));
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            String newName = Objects.toString(body.get("name"), "");
            int newAge = Integer.parseInt(Objects.toString(body.get("age"), "0"));

            try (Connection c = Database.connect()) {
                Member existing = findMember(c, id);
                Member updated = memberUpdateService.updateMember(existing, newName, newAge);
                try (PreparedStatement ps = c.prepareStatement("UPDATE members SET name=?, age=? WHERE id=?")) {
                    ps.setString(1, updated.getName());
                    ps.setInt(2, updated.getAge());
                    ps.setInt(3, id);
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", "Member updated successfully"));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        app.delete("/api/members/{id}", ctx -> {
            int id = Integer.parseInt(ctx.pathParam("id"));
            try (Connection c = Database.connect()) {
                Member m = findMember(c, id);
                boolean hasActive = hasActiveSubscription(c, id, LocalDate.now());
                String msg = memberDeletionService.deleteMember(m, hasActive);
                try (PreparedStatement ps = c.prepareStatement("DELETE FROM members WHERE id=?")) {
                    ps.setInt(1, id);
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", msg));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        // ===== PLANS: Req #6 =====
        app.get("/api/plans", ctx -> {
            List<Map<String, Object>> list = new ArrayList<>();
            try (Connection c = Database.connect();
                 Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT * FROM plans ORDER BY id DESC")) {
                while (rs.next()) {
                    list.add(Map.of(
                            "id", rs.getInt("id"),
                            "name", rs.getString("name"),
                            "price", rs.getDouble("price"),
                            "durationMonths", rs.getInt("duration_months")
                    ));
                }
            }
            ctx.json(list);
        });

        app.post("/api/plans", ctx -> {
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            String name = Objects.toString(body.get("name"), "");
            double price = Double.parseDouble(Objects.toString(body.get("price"), "0"));
            int duration = Integer.parseInt(Objects.toString(body.get("durationMonths"), "0"));

            try {
                String msg = planService.addPlan(name, price, duration);
                try (Connection c = Database.connect();
                     PreparedStatement ps = c.prepareStatement(
                             "INSERT INTO plans(name, price, duration_months) VALUES (?, ?, ?)")) {
                    ps.setString(1, name.trim());
                    ps.setDouble(2, price);
                    ps.setInt(3, duration);
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", msg));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        // ===== SUBSCRIPTIONS: Req #7, #8, #9, #10, #18 =====
        app.get("/api/subscriptions", ctx -> {
            List<Map<String, Object>> list = new ArrayList<>();
            LocalDate today = LocalDate.now();
            try (Connection c = Database.connect();
                 Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("""
                     SELECT s.id, m.name AS member_name, m.age AS member_age, p.name AS plan_name,
                            p.price AS plan_price, s.start_date, s.end_date, s.cancelled
                     FROM subscriptions s
                     JOIN members m ON s.member_id = m.id
                     JOIN plans p ON s.plan_id = p.id
                     ORDER BY s.id DESC
                 """)) {
                while (rs.next()) {
                    String endStr = rs.getString("end_date");
                    int daysLeft = (int) ChronoUnit.DAYS.between(today, LocalDate.parse(endStr));
                    boolean cancelled = rs.getInt("cancelled") == 1;
                    boolean alert = !cancelled && notificationService.shouldNotifyBeforeExpiry(
                            new Member(rs.getString("member_name"), rs.getInt("member_age")), daysLeft);
                    list.add(Map.of(
                            "id", rs.getInt("id"),
                            "memberName", rs.getString("member_name"),
                            "planName", rs.getString("plan_name"),
                            "planPrice", rs.getDouble("plan_price"),
                            "startDate", rs.getString("start_date"),
                            "endDate", endStr,
                            "cancelled", cancelled,
                            "expiryAlert", alert,
                            "daysLeft", daysLeft
                    ));
                }
            }
            ctx.json(list);
        });

        app.post("/api/enroll", ctx -> {
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            int memberId = Integer.parseInt(Objects.toString(body.get("memberId"), "0"));
            int planId = Integer.parseInt(Objects.toString(body.get("planId"), "0"));
            LocalDate startDate = LocalDate.parse(Objects.toString(body.get("startDate"), LocalDate.now().toString()));
            LocalDate today = LocalDate.now();

            try (Connection c = Database.connect()) {
                Member member = findMember(c, memberId);
                Plan plan = findPlan(c, planId);
                Subscription existing = latestActiveSubscription(c, memberId);

                Subscription newSub = enrollmentService.enroll(member, plan, startDate, existing, today);

                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO subscriptions(member_id, plan_id, start_date, end_date) VALUES (?, ?, ?, ?)")) {
                    ps.setInt(1, memberId);
                    ps.setInt(2, planId);
                    ps.setString(3, startDate.toString());
                    ps.setString(4, newSub.getEndDate().toString());
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", "Enrollment successful — ends on " + newSub.getEndDate()));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        app.post("/api/subscriptions/{id}/renew", ctx -> {
            int subId = Integer.parseInt(ctx.pathParam("id"));
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            int months = Integer.parseInt(Objects.toString(body.get("months"), "0"));
            LocalDate today = LocalDate.now();

            try (Connection c = Database.connect()) {
                Subscription sub = null;
                try (PreparedStatement ps = c.prepareStatement("SELECT end_date FROM subscriptions WHERE id=? AND cancelled=0")) {
                    ps.setInt(1, subId);
                    ResultSet rs = ps.executeQuery();
                    if (rs.next()) sub = new Subscription(LocalDate.parse(rs.getString("end_date")));
                }
                if (sub == null) {
                    ctx.status(404).json(Map.of("ok", false, "message", "Subscription not found"));
                    return;
                }
                String msg = subscriptionService.renewSubscription(sub, months, today);
                try (PreparedStatement ps = c.prepareStatement("UPDATE subscriptions SET end_date=? WHERE id=?")) {
                    ps.setString(1, sub.getEndDate().toString());
                    ps.setInt(2, subId);
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", msg + " — new end: " + sub.getEndDate()));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        app.post("/api/subscriptions/{id}/cancel", ctx -> {
            int subId = Integer.parseInt(ctx.pathParam("id"));
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            LocalDate cancelDate = LocalDate.parse(Objects.toString(body.get("date"), LocalDate.now().toString()));

            try (Connection c = Database.connect()) {
                Subscription sub = null;
                try (PreparedStatement ps = c.prepareStatement("""
                    SELECT s.start_date, s.end_date, s.cancelled, p.price
                    FROM subscriptions s JOIN plans p ON s.plan_id = p.id WHERE s.id=?
                """)) {
                    ps.setInt(1, subId);
                    ResultSet rs = ps.executeQuery();
                    if (rs.next()) {
                        sub = new Subscription(
                                LocalDate.parse(rs.getString("start_date")),
                                LocalDate.parse(rs.getString("end_date")),
                                rs.getDouble("price")
                        );
                        sub.setCancelled(rs.getInt("cancelled") == 1);
                    }
                }
                double refund = cancellationService.cancelSubscription(sub, cancelDate);
                try (PreparedStatement ps = c.prepareStatement("UPDATE subscriptions SET cancelled=1 WHERE id=?")) {
                    ps.setInt(1, subId);
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", String.format("Subscription cancelled — refund: %.2f JOD", refund)));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        // ===== DISCOUNTS: Req #12, #13, #14 =====
        app.get("/api/discount", ctx -> {
            double basePrice = Double.parseDouble(Objects.toString(ctx.queryParam("price"), "0"));
            int months = Integer.parseInt(Objects.toString(ctx.queryParam("months"), "1"));
            int age = Integer.parseInt(Objects.toString(ctx.queryParam("age"), "25"));
            int longPct = discountService.longTermDiscountPercent(months);
            int stuPct = discountService.studentDiscountPercent(age);
            int bestPct = discountService.highestDiscountPercent(months, age);
            double finalPrice = discountService.finalPrice(basePrice, bestPct);
            ctx.json(Map.of("longTerm", longPct, "student", stuPct, "applied", bestPct, "finalPrice", finalPrice));
        });

        // ===== LATE FEE: Req #15 =====
        app.get("/api/late-fee", ctx -> {
            int days = Integer.parseInt(Objects.toString(ctx.queryParam("days"), "0"));
            ctx.json(Map.of("daysLate", days, "fee", lateFeeService.calculateLateFee(days)));
        });

        // ===== ATTENDANCE: Req #16 & #17 =====
        app.post("/api/attendance", ctx -> {
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            int memberId = Integer.parseInt(Objects.toString(body.get("memberId"), "0"));
            LocalDate visitDate = LocalDate.parse(Objects.toString(body.get("date"), LocalDate.now().toString()));

            try (Connection c = Database.connect()) {
                Member m = findMember(c, memberId);
                Subscription sub = latestActiveSubscription(c, memberId);
                LocalDate endDate = sub == null ? null : sub.getEndDate();
                int visits = 0;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT COUNT(*) FROM attendance WHERE member_id=? AND substr(check_in_date,1,7)=?")) {
                    ps.setInt(1, memberId);
                    ps.setString(2, visitDate.toString().substring(0, 7));
                    ResultSet rs = ps.executeQuery();
                    if (rs.next()) visits = rs.getInt(1);
                }
                String msg = attendanceService.recordAttendance(m, endDate, visitDate, visits);
                try (PreparedStatement ps = c.prepareStatement(
                        "INSERT INTO attendance(member_id, check_in_date) VALUES (?, ?)")) {
                    ps.setInt(1, memberId);
                    ps.setString(2, visitDate.toString());
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", msg + " (monthly visits: " + (visits + 1) + "/30)"));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        // ===== PAYMENTS & REVENUE REPORT: Req #11 & #20 =====
        app.post("/api/payments", ctx -> {
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            double planPrice = Double.parseDouble(Objects.toString(body.get("planPrice"), "0"));
            double amount = Double.parseDouble(Objects.toString(body.get("amount"), "0"));
            LocalDate date = LocalDate.parse(Objects.toString(body.get("date"), LocalDate.now().toString()));

            try {
                String msg = paymentService.recordPayment(planPrice, amount, date);
                try (Connection c = Database.connect();
                     PreparedStatement ps = c.prepareStatement("INSERT INTO payments(amount, date) VALUES (?, ?)")) {
                    ps.setDouble(1, amount);
                    ps.setString(2, date.toString());
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", msg));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        app.get("/api/revenue", ctx -> {
            int month = Integer.parseInt(Objects.toString(ctx.queryParam("month"), "1"));
            int year = Integer.parseInt(Objects.toString(ctx.queryParam("year"), "2026"));
            try (Connection c = Database.connect();
                 Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT amount, date FROM payments")) {
                List<Payment> payments = new ArrayList<>();
                while (rs.next()) {
                    payments.add(new Payment(rs.getDouble("amount"), LocalDate.parse(rs.getString("date"))));
                }
                double total = reportService.monthlyRevenue(payments, month, year);
                ctx.json(Map.of("ok", true, "month", month, "year", year, "total", total));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", e.getMessage()));
            }
        });

        System.out.println("Gym Membership System running at http://localhost:8081");
    }

    private static Member findMember(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT name, age FROM members WHERE id=?")) {
            ps.setInt(1, id);
            ResultSet rs = ps.executeQuery();
            return rs.next() ? new Member(rs.getString("name"), rs.getInt("age")) : null;
        }
    }

    private static Plan findPlan(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT name, price, duration_months FROM plans WHERE id=?")) {
            ps.setInt(1, id);
            ResultSet rs = ps.executeQuery();
            return rs.next() ? new Plan(rs.getString("name"), rs.getDouble("price"), rs.getInt("duration_months")) : null;
        }
    }

    private static Subscription latestActiveSubscription(Connection c, int memberId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT end_date FROM subscriptions WHERE member_id=? AND cancelled=0 ORDER BY end_date DESC LIMIT 1")) {
            ps.setInt(1, memberId);
            ResultSet rs = ps.executeQuery();
            return rs.next() ? new Subscription(LocalDate.parse(rs.getString("end_date"))) : null;
        }
    }

    private static boolean hasActiveSubscription(Connection c, int memberId, LocalDate today) throws SQLException {
        Subscription s = latestActiveSubscription(c, memberId);
        return s != null && !s.getEndDate().isBefore(today);
    }
}