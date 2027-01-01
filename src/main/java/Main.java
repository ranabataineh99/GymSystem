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
import repository.MemberRepositoryImpl;
import repository.PromotionRepository;
import java.util.*;

public class Main {
    @SuppressWarnings("unchecked")
    public static void main(String[] args) {
        Database.init();
        try (Connection c = Database.connect()) {
            db.PaymentStore.linkAll(c);
            db.ScheduleStore.refreshLateFees(c, LocalDate.now());
        } catch (SQLException e) {
            throw new RuntimeException("Failed to refresh late fees", e);
        }

        MemberService memberService = new MemberService(new MemberRepositoryImpl());
        MemberUpdateService memberUpdateService = new MemberUpdateService();
        MemberDeletionService memberDeletionService = new MemberDeletionService();
        MemberSearchService memberSearchService = new MemberSearchService();
        PlanService planService = new PlanService();
        EnrollmentService enrollmentService = new EnrollmentService();
        SubscriptionService subscriptionService = new SubscriptionService();
        CancellationService cancellationService = new CancellationService();
        DiscountService discountService = new DiscountService();
        LateFeeService lateFeeService = new LateFeeService();
        PaymentService paymentService = new PaymentService();
        AttendanceService attendanceService = new AttendanceService();
        NotificationService notificationService = new NotificationService();
        ReportService reportService = new ReportService();
        PromotionService promotionService = new PromotionService();
        PromotionRepository promotions = new PromotionRepository();
        SmsSender smsSender = new TwilioSmsSender();
        ExpirySmsService expirySms = new ExpirySmsService(smsSender);

        Javalin app = Javalin.create(config ->
                config.staticFiles.add("/public", Location.CLASSPATH)
        ).start(8081);

        app.exception(Exception.class, (e, ctx) ->
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e))));

        // ===== MEMBERS: Req #1, #2, #3, #4, #5, #19 =====
        app.get("/api/members", ctx -> {
            String q = ctx.queryParam("q");
            List<Map<String, Object>> list = new ArrayList<>();
            List<Member> allMembers = new ArrayList<>();

            try (Connection c = Database.connect();
                 Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT * FROM members WHERE deleted=0 ORDER BY id DESC")) {
                while (rs.next()) {
                    String name = rs.getString("name");
                    int age = rs.getInt("age");
                    allMembers.add(new Member(name, age));
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getInt("id"));
                    row.put("name", name);
                    row.put("age", age);
                    row.put("email", Objects.toString(rs.getString("email"), ""));
                    row.put("phone", Objects.toString(rs.getString("phone"), ""));
                    list.add(row);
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

        app.get("/api/members/{id}/details", ctx -> {
            int id = parseIntSafe(ctx.pathParam("id"), 0);
            LocalDate today = LocalDate.now();
            try (Connection c = Database.connect()) {
                db.ScheduleStore.refreshLateFees(c, today);
                Map<String, Object> memberInfo = null;
                try (PreparedStatement ps = c.prepareStatement("SELECT * FROM members WHERE id=? AND deleted=0")) {
                    ps.setInt(1, id);
                    ResultSet rs = ps.executeQuery();
                    if (rs.next()) {
                        memberInfo = Map.of(
                                "id", rs.getInt("id"),
                                "name", rs.getString("name"),
                                "age", rs.getInt("age"),
                                "email", Objects.toString(rs.getString("email"), ""),
                                "phone", Objects.toString(rs.getString("phone"), "")
                        );
                    }
                }
                if (memberInfo == null) {
                    ctx.status(404).json(Map.of("ok", false, "message", "Member not found"));
                    return;
                }

                // Subscriptions
                List<Map<String, Object>> subs = new ArrayList<>();
                try (PreparedStatement ps = c.prepareStatement("""
                    SELECT s.*, m.name AS member_name, m.age AS member_age, p.name AS plan_name, p.price AS plan_price
                    FROM subscriptions s JOIN plans p ON s.plan_id = p.id JOIN members m ON s.member_id = m.id
                    WHERE s.member_id=? ORDER BY s.id DESC
                """)) {
                    ps.setInt(1, id);
                    ResultSet rs = ps.executeQuery();
                    while (rs.next()) {
                        subs.add(buildSubRow(rs, today, notificationService));
                    }
                }

                // Payments
                List<Map<String, Object>> payments = new ArrayList<>();
                double totalPaid = 0.0;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM payments WHERE member_id=? ORDER BY id DESC")) {
                    ps.setInt(1, id);
                    ResultSet rs = ps.executeQuery();
                    while (rs.next()) {
                        double amt = rs.getDouble("amount");
                        totalPaid += amt;
                        Map<String, Object> p = new LinkedHashMap<>();
                        p.put("id", rs.getInt("id"));
                        p.put("subscriptionId", rs.getObject("subscription_id"));
                        p.put("amount", amt);
                        p.put("date", rs.getString("date"));
                        p.put("note", Objects.toString(rs.getString("note"), ""));
                        payments.add(p);
                    }
                }

                // Attendance
                List<String> attendance = new ArrayList<>();
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT check_in_date FROM attendance WHERE member_id=? ORDER BY check_in_date DESC")) {
                    ps.setInt(1, id);
                    ResultSet rs = ps.executeQuery();
                    while (rs.next()) attendance.add(rs.getString("check_in_date"));
                }

                // Late Fees
                List<Map<String, Object>> lateFees = new ArrayList<>();
                double unpaidFees = 0.0;
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM late_fees WHERE member_id=? ORDER BY id DESC")) {
                    ps.setInt(1, id);
                    ResultSet rs = ps.executeQuery();
                    while (rs.next()) {
                        Map<String, Object> lf = buildFeeRow(rs);
                        unpaidFees += (double) lf.get("outstanding");
                        lateFees.add(lf);
                    }
                }

                // Cancellations
                List<Map<String, Object>> cancels = new ArrayList<>();
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT * FROM cancellations WHERE member_id=? ORDER BY id DESC")) {
                    ps.setInt(1, id);
                    ResultSet rs = ps.executeQuery();
                    while (rs.next()) {
                        cancels.add(Map.of(
                                "subscriptionId", rs.getInt("subscription_id"),
                                "amountPaid", rs.getDouble("amount_paid"),
                                "refundAmount", rs.getDouble("refund_amount"),
                                "reason", rs.getString("reason"),
                                "cancelledDate", rs.getString("cancelled_date")
                        ));
                    }
                }

                double totalDue = subs.stream()
                        .filter(s -> !Boolean.TRUE.equals(s.get("cancelled")))
                        .mapToDouble(s -> ((Number) s.get("finalPrice")).doubleValue())
                        .sum();
                // Per subscription: late fees and payments of cancelled subscriptions don't count
                double remaining = subs.stream()
                        .mapToDouble(s -> ((Number) s.get("remaining")).doubleValue())
                        .sum();

                Map<String, Object> resp = new LinkedHashMap<>();
                resp.put("member", memberInfo);
                resp.put("subscriptions", subs);
                resp.put("payments", payments);
                resp.put("attendance", attendance);
                resp.put("lateFees", lateFees);
                resp.put("cancellations", cancels);
                resp.put("totalDue", totalDue);
                resp.put("totalPaid", totalPaid);
                resp.put("remaining", remaining);
                resp.put("unpaidLateFees", unpaidFees);
                ctx.json(resp);
            }
        });

        app.post("/api/members", ctx -> {
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            String name = Objects.toString(body.get("name"), "").trim();
            int age = parseIntSafe(body.get("age"), -1);
            String email = Objects.toString(body.get("email"), "").trim();
            String phone = Objects.toString(body.get("phone"), "").trim();

            try {
                String message = memberService.registerMember(name, age, email, phone);
                ctx.json(Map.of("ok", true, "message", message));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e)));
            }
        });

        app.put("/api/members/{id}", ctx -> {
            int id = parseIntSafe(ctx.pathParam("id"), 0);
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            String newName = Objects.toString(body.get("name"), "");
            int newAge = parseIntSafe(body.get("age"), -1);
            String newEmail = body.containsKey("email") ? Objects.toString(body.get("email"), "") : null;
            String newPhone = body.containsKey("phone") ? Objects.toString(body.get("phone"), "") : null;

            try (Connection c = Database.connect()) {
                Member existing = findMember(c, id);
                Member updated = memberUpdateService.updateMember(existing, newName, newAge, newEmail, newPhone);
                if (!Objects.equals(updated.getPhone(), existing.getPhone())) {
                    memberService.validatePhone(updated.getPhone());
                }
                if (!Objects.equals(updated.getEmail(), existing.getEmail())) {
                    memberService.validateEmail(updated.getEmail());
                }
                try (PreparedStatement ps = c.prepareStatement("UPDATE members SET name=?, age=?, email=?, phone=? WHERE id=?")) {
                    ps.setString(1, updated.getName());
                    ps.setInt(2, updated.getAge());
                    ps.setString(3, updated.getEmail());
                    ps.setString(4, updated.getPhone());
                    ps.setInt(5, id);
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", "Member updated successfully"));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e)));
            }
        });

        app.delete("/api/members/{id}", ctx -> {
            int id = parseIntSafe(ctx.pathParam("id"), 0);
            try (Connection c = Database.connect()) {
                Member m = findMember(c, id);
                boolean hasActive = hasActiveSubscription(c, id, LocalDate.now());
                db.ScheduleStore.refreshLateFees(c, LocalDate.now());
                String msg = memberDeletionService.deleteMember(m, hasActive, db.PaymentStore.outstanding(c, id));
                // Members with history are hidden, so financial records stay intact
                String sql = hasHistory(c, id)
                        ? "UPDATE members SET deleted=1, email=NULL WHERE id=?"
                        : "DELETE FROM members WHERE id=?";
                try (PreparedStatement ps = c.prepareStatement(sql)) {
                    ps.setInt(1, id);
                    ps.executeUpdate();
                }
                ctx.json(Map.of("ok", true, "message", msg));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e)));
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
            double price = parseDoubleSafe(body.get("price"), -1);
            int duration = parseIntSafe(body.get("durationMonths"), -1);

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
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e)));
            }
        });

        // ===== SUBSCRIPTIONS: Req #7, #8, #9, #10, #12-#14, #18 =====
        app.get("/api/subscriptions", ctx -> {
            List<Map<String, Object>> list = new ArrayList<>();
            LocalDate today = LocalDate.now();
            try (Connection c = Database.connect()) {
                db.ScheduleStore.refreshLateFees(c, today);
                try (Statement s = c.createStatement();
                     ResultSet rs = s.executeQuery("""
                         SELECT s.*, m.name AS member_name, m.age AS member_age, p.name AS plan_name, p.price AS plan_price
                         FROM subscriptions s
                         JOIN members m ON s.member_id = m.id
                         JOIN plans p ON s.plan_id = p.id
                         ORDER BY s.id DESC
                     """)) {
                    while (rs.next()) {
                        list.add(buildSubRow(rs, today, notificationService));
                    }
                }
            }
            ctx.json(list);
        });

        app.post("/api/enroll", ctx -> {
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            int memberId = parseIntSafe(body.get("memberId"), 0);
            int planId = parseIntSafe(body.get("planId"), 0);
            LocalDate startDate = LocalDate.parse(Objects.toString(body.get("startDate"), LocalDate.now().toString()));
            LocalDate today = LocalDate.now();

            try (Connection c = Database.connect()) {
                c.setAutoCommit(false);
                try {
                    Member member = findMember(c, memberId);
                    Plan plan = findPlan(c, planId);
                    Subscription existing = latestActiveSubscription(c, memberId);
                    Subscription newSub = enrollmentService.enroll(member, plan, startDate, existing, today);

                    DiscountService.StudentType studentType = parseStudentType(body.get("studentType"));
                    boolean declared = Boolean.parseBoolean(Objects.toString(body.get("declared"), "false"));
                    var applied = promotionService.best(plan.getPrice(), plan.getDurationMonths(), studentType,
                            db.StudentVerifications.status(studentType, declared), promotions.findAll(c), today);
                    int appliedPct = "PERCENTAGE".equals(applied.type()) ? (int) Math.round(applied.value()) : 0;
                    String discountType = applied.name();
                    double finalPrice = applied.finalPrice();
                    PaymentService.Frequency frequency = paymentService.frequencyFor(plan.getDurationMonths());
                    var schedule = paymentService.buildAutoSchedule(finalPrice, plan.getDurationMonths(),
                            startDate, newSub.getEndDate(), today);
                    double initial = schedule.get(0).amount();
                    double received = parseDoubleSafe(body.get("initialPayment"), 0);
                    long receivedCents = Math.round(received * 100);
                    long initialCents = Math.round(initial * 100);
                    long finalCents = Math.round(finalPrice * 100);
                    if (receivedCents < initialCents) {
                        throw new IllegalArgumentException(String.format(
                                "Minimum initial payment of %.2f JOD (5%% of %.2f) is required to complete enrollment", initial, finalPrice));
                    }
                    if (receivedCents > finalCents) {
                        throw new IllegalArgumentException(String.format(
                                "Initial payment cannot exceed subscription price (%.2f JOD)", finalPrice));
                    }
                    try (PreparedStatement ps = c.prepareStatement(
                            "INSERT INTO subscriptions(member_id, plan_id, start_date, end_date, base_price, discount_percent, discount_type, final_price) VALUES (?, ?, ?, ?, ?, ?, ?, ?)")) {
                        ps.setInt(1, memberId);
                        ps.setInt(2, planId);
                        ps.setString(3, startDate.toString());
                        ps.setString(4, newSub.getEndDate().toString());
                        ps.setDouble(5, plan.getPrice());
                        ps.setInt(6, appliedPct);
                        ps.setString(7, discountType);
                        ps.setDouble(8, finalPrice);
                        ps.executeUpdate();
                    }
                    int newId;
                    try (Statement s = c.createStatement();
                         ResultSet rs = s.executeQuery("SELECT last_insert_rowid()")) {
                        rs.next();
                        newId = rs.getInt(1);
                    }
                    db.ScheduleStore.save(c, newId, frequency, schedule);
                    db.PaymentStore.recordInitial(c, newId, received, today.toString());
                    promotions.saveSnapshot(c, newId, applied);
                    db.StudentVerifications.saveDeclaration(c, memberId, newId, studentType, declared);
                    c.commit();
                    String instInfo = schedule.size() > 1
                            ? String.format("%d installment(s), first on %s", schedule.size() - 1, schedule.get(1).dueDate())
                            : "No remaining installments";
                    ctx.json(Map.of("ok", true, "message",
                            String.format("Enrollment successful — start %s, ends %s | Base: %.2f | Discount: %s = %.2f | Price: %.2f JOD | Paid now: %.2f | %s",
                                    startDate, newSub.getEndDate(), plan.getPrice(), discountType, applied.amount(), finalPrice, received, instInfo)));
                } catch (Exception e) {
                    c.rollback();
                    throw e;
                } finally {
                    c.setAutoCommit(true);
                }
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e)));
            }
        });

        app.post("/api/subscriptions/{id}/cancel", ctx -> {
            int subId = parseIntSafe(ctx.pathParam("id"), 0);
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            LocalDate cancelDate = LocalDate.parse(Objects.toString(body.get("date"), LocalDate.now().toString()));

            try (Connection c = Database.connect()) {
                c.setAutoCommit(false);
                try {
                    Subscription sub = null;
                    int memberId = 0;
                    double paidAmount = 0.0;
                    Integer originalPaymentId = null;

                    try (PreparedStatement ps = c.prepareStatement("""
                        SELECT s.member_id, s.start_date, s.end_date, s.cancelled, s.final_price, p.price
                        FROM subscriptions s JOIN plans p ON s.plan_id = p.id WHERE s.id=?
                    """)) {
                        ps.setInt(1, subId);
                        ResultSet rs = ps.executeQuery();
                        if (rs.next()) {
                            memberId = rs.getInt("member_id");
                            paidAmount = getPaidForSubscription(c, subId);
                            originalPaymentId = getFirstPaymentId(c, subId);
                            double baseForRefund = paidAmount > 0 ? paidAmount :
                                    (rs.getDouble("final_price") > 0 ? rs.getDouble("final_price") : rs.getDouble("price"));
                            sub = new Subscription(
                                    LocalDate.parse(rs.getString("start_date")),
                                    LocalDate.parse(rs.getString("end_date")),
                                    baseForRefund
                            );
                            sub.setCancelled(rs.getInt("cancelled") == 1);
                        }
                    }
                    double refund = paidAmount > 0 ? cancellationService.cancelSubscription(sub, cancelDate, LocalDate.now()) : 0.0;
                    if (paidAmount == 0) {
                        cancellationService.cancelSubscription(sub, cancelDate, LocalDate.now());
                    }
                    String reason = paidAmount == 0 ? "No payment recorded for this subscription"
                            : (refund > 0 ? "Cancelled within 3-day refund window" : "Cancelled after 3-day refund window");

                    try (PreparedStatement ps = c.prepareStatement(
                            "UPDATE subscriptions SET cancelled=1, cancellation_date=?, refund_amount=? WHERE id=?")) {
                        ps.setString(1, cancelDate.toString());
                        ps.setDouble(2, refund);
                        ps.setInt(3, subId);
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = c.prepareStatement("""
                        INSERT INTO cancellations(member_id, subscription_id, original_payment_id, amount_paid, refund_amount, reason, cancelled_date)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                    """)) {
                        ps.setInt(1, memberId);
                        ps.setInt(2, subId);
                        if (originalPaymentId == null) ps.setNull(3, Types.INTEGER);
                        else ps.setInt(3, originalPaymentId);
                        ps.setDouble(4, paidAmount);
                        ps.setDouble(5, refund);
                        ps.setString(6, reason);
                        ps.setString(7, cancelDate.toString());
                        ps.executeUpdate();
                    }
                    c.commit();
                    ctx.json(Map.of("ok", true, "message",
                            String.format("Cancelled | Paid: %.2f JOD | Refund: %.2f JOD (%s) — recorded only, hand the money back separately", paidAmount, refund, reason)));
                } catch (Exception e) {
                    c.rollback();
                    throw e;
                } finally {
                    c.setAutoCommit(true);
                }
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e)));
            }
        });

        // ===== LATE FEES (linked to subscriptions, no double charging): Req #15 =====
        app.get("/api/late-fees", ctx -> {
            List<Map<String, Object>> list = new ArrayList<>();
            try (Connection c = Database.connect()) {
                db.ScheduleStore.refreshLateFees(c, LocalDate.now());
                try (Statement s = c.createStatement();
                     ResultSet rs = s.executeQuery("""
                         SELECT lf.*, m.name AS member_name, m.phone AS member_phone
                         FROM late_fees lf LEFT JOIN members m ON lf.member_id = m.id
                         ORDER BY lf.id DESC
                     """)) {
                    while (rs.next()) {
                        Map<String, Object> row = buildFeeRow(rs);
                        row.put("memberName", Objects.toString(rs.getString("member_name"), "—"));
                        row.put("phone", Objects.toString(rs.getString("member_phone"), ""));
                        list.add(row);
                    }
                }
            }
            ctx.json(list);
        });

        app.post("/api/late-fees/{id}/pay", ctx -> {
            int feeId = parseIntSafe(ctx.pathParam("id"), 0);
            try (Connection c = Database.connect()) {
                double amount = db.ScheduleStore.payLateFee(c, feeId, LocalDate.now());
                ctx.json(Map.of("ok", true, "message", String.format("Late fee paid: %.2f JOD", amount)));
            }
        });

        // ===== PAYMENT SCHEDULES =====
        app.get("/api/subscriptions/{id}/schedule", ctx -> {
            int subId = parseIntSafe(ctx.pathParam("id"), 0);
            LocalDate today = LocalDate.now();
            try (Connection c = Database.connect()) {
                List<Map<String, Object>> list = new ArrayList<>();
                for (PaymentService.InstallmentState st : db.ScheduleStore.states(c, subId, today)) {
                    int days = lateFeeService.daysLate(st.installment().dueDate(), st.paidOn(), today);
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("seq", st.installment().seq());
                    row.put("dueDate", st.installment().dueDate().toString());
                    row.put("amount", st.installment().amount());
                    row.put("paid", st.paid());
                    row.put("remaining", st.remaining());
                    row.put("status", st.status().name());
                    row.put("daysLate", days);
                    row.put("lateFee", db.ScheduleStore.fee(c, subId, st.installment().seq()));
                    list.add(row);
                }
                ctx.json(list);
            }
        });

        // Sets the schedule of a subscription created before schedules existed
        app.post("/api/subscriptions/{id}/schedule", ctx -> {
            int subId = parseIntSafe(ctx.pathParam("id"), 0);
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            LocalDate today = LocalDate.now();
            try (Connection c = Database.connect()) {
                c.setAutoCommit(false);
                try {
                    List<db.LegacySubscription> found = new ArrayList<>();
                    try (PreparedStatement ps = c.prepareStatement("""
                        SELECT s.start_date, s.end_date, COALESCE(NULLIF(s.final_price, 0), p.price), p.duration_months
                        FROM subscriptions s JOIN plans p ON p.id = s.plan_id
                        WHERE s.id=? AND s.cancelled=0 AND s.payment_frequency IS NULL
                    """)) {
                        ps.setInt(1, subId);
                        ResultSet rs = ps.executeQuery();
                        if (rs.next()) {
                            found.add(new db.LegacySubscription(LocalDate.parse(rs.getString(1)),
                                    LocalDate.parse(rs.getString(2)), rs.getDouble(3), rs.getInt(4)));
                        }
                    }
                    if (found.isEmpty()) {
                        throw new IllegalArgumentException("Subscription not found, cancelled, or already scheduled");
                    }
                    db.LegacySubscription old = found.get(0);
                    PaymentService.Frequency frequency = parseFrequency(body.get("frequency"));
                    LocalDate firstDue = parseFirstDue(body.get("firstDueDate"), old.start(), old.planEnd(), today);
                    // The price covers the plan's months only, so renewals do not extend the installments
                    var schedule = paymentService.buildSchedule(old.price(), old.months(), frequency, firstDue, old.planEnd());
                    db.ScheduleStore.save(c, subId, frequency, schedule);
                    c.commit();
                    ctx.json(Map.of("ok", true, "message",
                            "Schedule saved: " + schedule.size() + " installment(s), first on " + firstDue));
                } catch (Exception e) {
                    c.rollback();
                    throw e;
                } finally {
                    c.setAutoCommit(true);
                }
            }
        });

        // ===== NOTIFICATIONS: Req #18 =====
        app.get("/api/notifications", ctx -> {
            try (Connection c = Database.connect()) {
                List<NotificationService.Candidate> candidates = new ArrayList<>();
                try (Statement s = c.createStatement();
                     ResultSet rs = s.executeQuery("""
                         SELECT s.id, s.member_id, m.name, s.end_date, s.cancelled
                         FROM subscriptions s JOIN members m ON m.id = s.member_id WHERE m.deleted = 0
                     """)) {
                    while (rs.next()) {
                        candidates.add(new NotificationService.Candidate(rs.getInt(1), rs.getInt(2),
                                rs.getString(3), LocalDate.parse(rs.getString(4)), rs.getInt(5) == 1));
                    }
                }
                Set<String> dismissed = new HashSet<>();
                try (Statement s = c.createStatement();
                     ResultSet rs = s.executeQuery("SELECT subscription_id, end_date FROM notification_dismissals")) {
                    while (rs.next()) {
                        dismissed.add(rs.getInt(1) + "|" + rs.getString(2));
                    }
                }
                ctx.json(notificationService.expiryNotices(candidates, LocalDate.now(), dismissed).stream()
                        .map(n -> Map.of("subscriptionId", n.subscriptionId(), "memberName", n.memberName(),
                                "memberId", n.memberId(), "endDate", n.endDate().toString(), "daysLeft", n.daysLeft()))
                        .toList());
            }
        });

        app.post("/api/notifications/{id}/dismiss", ctx -> {
            int subId = parseIntSafe(ctx.pathParam("id"), 0);
            try (Connection c = Database.connect();
                 PreparedStatement ps = c.prepareStatement(
                         "INSERT OR IGNORE INTO notification_dismissals(subscription_id, end_date) "
                                 + "SELECT id, CASE WHEN end_date < ? THEN 'ended:' || end_date ELSE end_date END "
                                 + "FROM subscriptions WHERE id=?")) {
                ps.setString(1, LocalDate.now().toString());
                ps.setInt(2, subId);
                ps.executeUpdate();
                ctx.json(Map.of("ok", true, "message", "Notification dismissed"));
            }
        });

        app.get("/api/late-fee", ctx -> {
            int days = parseIntSafe(ctx.queryParam("days"), 0);
            ctx.json(Map.of("daysLate", days, "fee", lateFeeService.calculateLateFee(days)));
        });

        // ===== DISCOUNTS: Req #12, #13, #14 =====
        // ===== EXPIRY SMS: checked at startup, then every hour =====
        java.util.concurrent.Executors.newSingleThreadScheduledExecutor().scheduleWithFixedDelay(() -> {
            try (Connection c = Database.connect()) {
                expirySms.run(c, LocalDate.now());
            } catch (Exception e) {
                System.err.println("SMS job failed: " + e.getMessage());
            }
        }, 0, 1, java.util.concurrent.TimeUnit.HOURS);

        app.get("/api/sms", ctx -> {
            List<Map<String, Object>> list = new ArrayList<>();
            try (Connection c = Database.connect(); Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT n.*, m.name FROM sms_notifications n "
                         + "JOIN subscriptions s ON s.id = n.subscription_id JOIN members m ON m.id = s.member_id "
                         + "ORDER BY n.id DESC")) {
                while (rs.next()) {
                    list.add(Map.of("id", rs.getInt("id"), "name", rs.getString("name"),
                            "phone", Objects.toString(rs.getString("phone"), ""), "endDate", rs.getString("end_date"),
                            "stage", rs.getInt("stage"), "status", rs.getString("status"),
                            "attempts", rs.getInt("attempts"), "sentAt", rs.getString("sent_at"),
                            "error", Objects.toString(rs.getString("error"), "")));
                }
            }
            ctx.json(Map.of("configured", smsSender.isConfigured(), "rows", list));
        });
        // Sends what is due now; a failed message still gets 3 attempts in total
        app.post("/api/sms/run", ctx -> {
            if (!smsSender.isConfigured()) {
                throw new IllegalStateException("SMS provider is not configured: set the TWILIO_ variables");
            }
            try (Connection c = Database.connect()) {
                ctx.json(Map.of("ok", true, "message", "Sent " + expirySms.run(c, LocalDate.now()) + " message(s)"));
            }
        });

        // ===== PROMOTIONS =====
        app.delete("/api/promotions/{id}", ctx -> {
            try (Connection c = Database.connect()) {
                promotions.delete(c, parseIntSafe(ctx.pathParam("id"), 0));
            }
            ctx.json(Map.of("ok", true, "message", "Discount deleted"));
        });
        app.get("/api/promotions", ctx -> {
            try (Connection c = Database.connect()) {
                ctx.json(promotions.findAll(c).stream().map(p -> Map.of(
                        "id", p.id(), "name", p.name(), "description", Objects.toString(p.description(), ""),
                        "type", p.type().name(), "value", p.value(), "startDate", p.startDate().toString(),
                        "endDate", p.endDate().toString(), "active", p.active())).toList());
            }
        });
        app.post("/api/promotions", ctx -> {
            Map<String, Object> b = ctx.bodyAsClass(Map.class);
            var p = new model.Promotion(parseIntSafe(b.get("id"), 0), Objects.toString(b.get("name"), ""),
                    Objects.toString(b.get("description"), ""),
                    model.Promotion.Type.valueOf(Objects.toString(b.get("type"), "")),
                    parseDoubleSafe(b.get("value"), 0),
                    LocalDate.parse(Objects.toString(b.get("startDate"), "")),
                    LocalDate.parse(Objects.toString(b.get("endDate"), "")),
                    Boolean.parseBoolean(Objects.toString(b.get("active"), "true")));
            try (Connection c = Database.connect()) {
                promotions.save(c, p);
            }
            ctx.json(Map.of("ok", true, "message", "Discount saved"));
        });

        app.get("/api/discount", ctx -> {
            DiscountService.StudentType studentType = parseStudentType(ctx.queryParam("studentType"));
            boolean declared = "true".equals(ctx.queryParam("declared"));
            try (Connection c = Database.connect()) {
                var d = promotionService.best(parseDoubleSafe(ctx.queryParam("price"), 0),
                        parseIntSafe(ctx.queryParam("months"), 1), studentType,
                        db.StudentVerifications.status(studentType, declared),
                        promotions.findAll(c), LocalDate.now());
                ctx.json(Map.of("name", d.name(), "amount", d.amount(), "finalPrice", d.finalPrice(),
                        "initialPayment", d.finalPrice() > 0 ? paymentService.initialPayment(d.finalPrice()) : 0.0));
            }
        });

        // ===== ATTENDANCE + MULTI-MONTH REPORT: Req #16 & #17 =====
        app.get("/api/attendance", ctx -> {
            String from = Objects.toString(ctx.queryParam("from"), "2000-01-01");
            String to = Objects.toString(ctx.queryParam("to"), "2099-12-31");
            List<Map<String, Object>> list = new ArrayList<>();
            try (Connection c = Database.connect();
                 PreparedStatement ps = c.prepareStatement("""
                     SELECT a.id, a.member_id, m.name AS member_name, a.check_in_date
                     FROM attendance a JOIN members m ON a.member_id = m.id
                     WHERE a.check_in_date BETWEEN ? AND ?
                     ORDER BY a.check_in_date DESC, a.id DESC
                 """)) {
                ps.setString(1, from);
                ps.setString(2, to);
                ResultSet rs = ps.executeQuery();
                while (rs.next()) {
                    list.add(Map.of(
                            "id", rs.getInt("id"),
                            "memberId", rs.getInt("member_id"),
                            "memberName", rs.getString("member_name"),
                            "date", rs.getString("check_in_date")
                    ));
                }
            }
            ctx.json(Map.of("count", list.size(), "records", list));
        });

        app.post("/api/attendance", ctx -> {
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            int memberId = parseIntSafe(body.get("memberId"), 0);
            LocalDate visitDate = LocalDate.parse(Objects.toString(body.get("date"), LocalDate.now().toString()));

            try (Connection c = Database.connect()) {
                Member m = findMember(c, memberId);
                if (m == null) {
                    ctx.status(400).json(Map.of("ok", false, "message", "Member not found"));
                    return;
                }
                // Check duplicate visit same day
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT COUNT(*) FROM attendance WHERE member_id=? AND check_in_date=?")) {
                    ps.setInt(1, memberId);
                    ps.setString(2, visitDate.toString());
                    ResultSet rs = ps.executeQuery();
                    if (rs.next() && rs.getInt(1) > 0) {
                        ctx.status(400).json(Map.of("ok", false, "message", "Attendance already recorded for this member on " + visitDate));
                        return;
                    }
                }
                if (visitDate.isAfter(LocalDate.now())) {
                    throw new IllegalArgumentException("Check-in date cannot be in the future");
                }
                LocalDate endDate = subscriptionEndCovering(c, memberId, visitDate);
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
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e)));
            }
        });

        // ===== PAYMENTS (linked to member & subscription): Req #11 =====
        app.get("/api/payments", ctx -> {
            List<Map<String, Object>> list = new ArrayList<>();
            try (Connection c = Database.connect();
                 Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("""
                     SELECT p.id, p.member_id, p.subscription_id, p.amount, p.date, p.note,
                            m.name AS member_name,
                            (SELECT GROUP_CONCAT(CASE a.installment_seq WHEN 0 THEN 'Initial' ELSE '#' || a.installment_seq END
                                    || ': ' || PRINTF('%.2f', a.amount), ', ')
                             FROM payment_allocations a WHERE a.payment_id = p.id) AS covers
                     FROM payments p LEFT JOIN members m ON p.member_id = m.id
                     ORDER BY p.id DESC
                 """)) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getInt("id"));
                    row.put("memberId", rs.getObject("member_id"));
                    row.put("memberName", Objects.toString(rs.getString("member_name"), "—"));
                    row.put("subscriptionId", rs.getObject("subscription_id"));
                    row.put("amount", rs.getDouble("amount"));
                    row.put("date", rs.getString("date"));
                    row.put("note", Objects.toString(rs.getString("note"), ""));
                    row.put("installments", Objects.toString(rs.getString("covers"), "—"));
                    list.add(row);
                }
            }
            ctx.json(list);
        });

        app.post("/api/payments", ctx -> {
            Map<String, Object> body = ctx.bodyAsClass(Map.class);
            int subscriptionId = parseIntSafe(body.get("subscriptionId"), 0);
            double amount = parseDoubleSafe(body.get("amount"), -1);
            LocalDate date = LocalDate.parse(Objects.toString(body.get("date"), LocalDate.now().toString()));
            String note = Objects.toString(body.get("note"), "Subscription payment").trim();

            try (Connection c = Database.connect()) {
                if (amount <= 0) throw new IllegalArgumentException("Payment amount must be greater than zero");
                if (date.isAfter(LocalDate.now())) {
                    throw new IllegalArgumentException("Payment date cannot be in the future");
                }

                double newRemaining = db.PaymentStore.record(c, subscriptionId, amount, date.toString(), note);
                ctx.json(Map.of("ok", true, "message",
                        String.format("Payment recorded: %.2f JOD | Remaining: %.2f JOD", amount, newRemaining)));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e)));
            }
        });

        // ===== REVENUE REPORT (Actual vs Expected): Req #20 =====
        app.get("/api/revenue", ctx -> {
            int month = parseIntSafe(ctx.queryParam("month"), -1);
            int year = parseIntSafe(ctx.queryParam("year"), -1);
            try (Connection c = Database.connect()) {
                List<Payment> payments = new ArrayList<>();
                try (Statement s = c.createStatement();
                     ResultSet rs = s.executeQuery("SELECT amount, date FROM payments")) {
                    while (rs.next()) {
                        payments.add(new Payment(rs.getDouble("amount"), LocalDate.parse(rs.getString("date"))));
                    }
                }
                double actual = reportService.monthlyRevenue(payments, month, year);
                try (PreparedStatement ps = c.prepareStatement(
                        "SELECT COALESCE(SUM(refund_amount), 0) FROM cancellations WHERE substr(cancelled_date,1,7)=?")) {
                    ps.setString(1, String.format("%04d-%02d", year, month));
                    ResultSet rs = ps.executeQuery();
                    if (rs.next()) actual -= rs.getDouble(1);
                }

                // Expected revenue: non-cancelled subscriptions whose end_date falls in requested month/year
                double expected = 0.0;
                try (Statement s = c.createStatement();
                     ResultSet rs = s.executeQuery("""
                         SELECT s.end_date, s.final_price, p.price
                         FROM subscriptions s JOIN plans p ON s.plan_id = p.id
                         WHERE s.cancelled=0
                     """)) {
                    while (rs.next()) {
                        LocalDate end = LocalDate.parse(rs.getString("end_date"));
                        if (end.getMonthValue() == month && end.getYear() == year) {
                            expected += rs.getDouble("final_price") > 0 ? rs.getDouble("final_price") : rs.getDouble("price");
                        }
                    }
                }
                ctx.json(Map.of("ok", true, "month", month, "year", year, "actual", actual, "expected", expected));
            } catch (Exception e) {
                ctx.status(400).json(Map.of("ok", false, "message", friendlyError(e)));
            }
        });

        System.out.println("Gym Membership System running at http://localhost:8081");
    }

    private static Map<String, Object> buildSubRow(ResultSet rs, LocalDate today, NotificationService notif) throws SQLException {
        int subId = rs.getInt("id");
        String endStr = rs.getString("end_date");
        LocalDate end = LocalDate.parse(endStr);
        int daysLeft = (int) ChronoUnit.DAYS.between(today, end);
        boolean cancelled = rs.getInt("cancelled") == 1;
        boolean expired = !cancelled && end.isBefore(today);
        boolean alert = !cancelled && !expired && notif.shouldNotifyBeforeExpiry(
                new Member(rs.getString("member_name"), rs.getInt("member_age")), daysLeft);
        String status = cancelled ? "Cancelled" : (expired ? "Expired" : (alert ? "Expiring Soon" : "Active"));
        double finalPrice = rs.getDouble("final_price") > 0 ? rs.getDouble("final_price") : rs.getDouble("plan_price");

        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", subId);
        row.put("memberId", rs.getInt("member_id"));
        row.put("memberName", rs.getString("member_name"));
        row.put("planId", rs.getInt("plan_id"));
        row.put("planName", rs.getString("plan_name"));
        row.put("basePrice", rs.getDouble("base_price") > 0 ? rs.getDouble("base_price") : rs.getDouble("plan_price"));
        row.put("discountPercent", rs.getInt("discount_percent"));
        row.put("discountType", Objects.toString(rs.getString("discount_type"), "None"));
        row.put("finalPrice", finalPrice);
        row.put("startDate", rs.getString("start_date"));
        row.put("endDate", endStr);
        row.put("cancelled", cancelled);
        row.put("refund", rs.getDouble("refund_amount"));
        row.put("cancellationDate", rs.getString("cancellation_date"));
        row.put("expired", expired);
        row.put("expiryAlert", alert);
        row.put("daysLeft", daysLeft);
        row.put("status", status);
        try (Connection c2 = Database.connect()) {
            double paid = getPaidForSubscription(c2, subId);
            row.put("paid", paid);
            row.put("remaining", cancelled ? 0.0 : Math.max(0, finalPrice - paid));

            var states = db.ScheduleStore.states(c2, subId, today);
            String nextDue = null;
            double overdue = 0;
            for (var st : states) {
                if (cancelled || st.status() == PaymentService.PaymentStatus.PAID) continue;
                if (st.status() == PaymentService.PaymentStatus.OVERDUE) overdue += st.remaining();
                else if (nextDue == null) nextDue = st.installment().dueDate().toString();
            }
            row.put("frequency", rs.getString("payment_frequency"));
            row.put("nextDueDate", nextDue);
            row.put("overdueAmount", Math.round(overdue * 100) / 100.0);
            row.put("paymentStatus", overdue > 0 ? "OVERDUE"
                    : (double) row.get("remaining") <= 0 ? "PAID" : paid > 0 ? "PARTIALLY_PAID" : "UNPAID");
        }
        return row;
    }

    private static Map<String, Object> buildFeeRow(ResultSet rs) throws SQLException {
        double amount = rs.getDouble("amount");
        double paid = rs.getDouble("paid_amount");
        double outstanding = Math.max(0, Math.round((amount - paid) * 100) / 100.0);
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getInt("id"));
        row.put("subscriptionId", rs.getInt("subscription_id"));
        // Old records were calculated from the subscription end date and have no installment
        row.put("installment", rs.getObject("installment_seq"));
        row.put("dueDate", rs.getString("end_date_snapshot"));
        row.put("daysLate", rs.getInt("days_late"));
        row.put("amount", amount);
        row.put("paidAmount", paid);
        row.put("outstanding", outstanding);
        row.put("paid", outstanding == 0);
        row.put("status", outstanding == 0 ? "PAID" : paid > 0 ? "PARTIALLY_PAID" : "UNPAID");
        row.put("calculatedDate", rs.getString("calculated_date"));
        return row;
    }

    private static PaymentService.Frequency parseFrequency(Object val) {
        try {
            return PaymentService.Frequency.valueOf(Objects.toString(val, "").trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Choose a payment frequency");
        }
    }

    private static LocalDate parseFirstDue(Object val, LocalDate start, LocalDate end, LocalDate today) {
        String text = Objects.toString(val, "").trim();
        if (text.isEmpty()) throw new IllegalArgumentException("Choose the first due date");
        LocalDate due = LocalDate.parse(text);
        LocalDate earliest = start.isBefore(today) ? start : today;
        if (due.isBefore(earliest) || due.isAfter(end)) {
            throw new IllegalArgumentException("First due date must be between " + earliest + " and " + end);
        }
        return due;
    }

    private static double getPaidForSubscription(Connection c, int subId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COALESCE(SUM(amount), 0) FROM payments WHERE subscription_id=? AND note != 'Late fee payment'")) {
            ps.setInt(1, subId);
            ResultSet rs = ps.executeQuery();
            return rs.next() ? rs.getDouble(1) : 0.0;
        }
    }

    private static Integer getFirstPaymentId(Connection c, int subId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id FROM payments WHERE subscription_id=? ORDER BY id ASC LIMIT 1")) {
            ps.setInt(1, subId);
            ResultSet rs = ps.executeQuery();
            return rs.next() ? rs.getInt(1) : null;
        }
    }

    private static Member findMember(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT name, age, email, phone FROM members WHERE id=? AND deleted=0")) {
            ps.setInt(1, id);
            ResultSet rs = ps.executeQuery();
            return rs.next() ? new Member(rs.getString("name"), rs.getInt("age"),
                    rs.getString("email"), rs.getString("phone")) : null;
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
                "SELECT start_date, end_date FROM subscriptions WHERE member_id=? AND cancelled=0 ORDER BY end_date DESC LIMIT 1")) {
            ps.setInt(1, memberId);
            ResultSet rs = ps.executeQuery();
            return rs.next() ? new Subscription(LocalDate.parse(rs.getString("start_date")),
                    LocalDate.parse(rs.getString("end_date")), 0.0) : null;
        }
    }

    private static boolean hasActiveSubscription(Connection c, int memberId, LocalDate today) throws SQLException {
        Subscription s = latestActiveSubscription(c, memberId);
        return s != null && !s.getEndDate().isBefore(today);
    }

    private static boolean hasHistory(Connection c, int memberId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
            SELECT EXISTS(SELECT 1 FROM subscriptions WHERE member_id=?1)
                OR EXISTS(SELECT 1 FROM payments WHERE member_id=?1)
                OR EXISTS(SELECT 1 FROM attendance WHERE member_id=?1)
        """)) {
            ps.setInt(1, memberId);
            ResultSet rs = ps.executeQuery();
            return rs.next() && rs.getInt(1) == 1;
        }
    }

    private static LocalDate subscriptionEndCovering(Connection c, int memberId, LocalDate date) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT MAX(end_date) FROM subscriptions WHERE member_id=? AND cancelled=0 AND start_date<=? AND end_date>=?")) {
            ps.setInt(1, memberId);
            ps.setString(2, date.toString());
            ps.setString(3, date.toString());
            ResultSet rs = ps.executeQuery();
            String end = rs.next() ? rs.getString(1) : null;
            return end == null ? null : LocalDate.parse(end);
        }
    }

    private static DiscountService.StudentType parseStudentType(Object val) {
        String s = Objects.toString(val, "").trim();
        return s.isEmpty() ? DiscountService.StudentType.NONE : DiscountService.StudentType.valueOf(s);
    }

    private static int parseIntSafe(Object val, int fallback) {
        try { return Integer.parseInt(Objects.toString(val, "").trim()); } catch (Exception e) { return fallback; }
    }

    private static double parseDoubleSafe(Object val, double fallback) {
        try { return Double.parseDouble(Objects.toString(val, "").trim()); } catch (Exception e) { return fallback; }
    }

    private static String friendlyError(Exception e) {
        String msg = e.getMessage();
        if (msg == null) return "Operation failed";
        if (msg.contains("UNIQUE constraint failed: members.email")) return "Email already exists";
        if (msg.contains("UNIQUE constraint failed: attendance")) return "Attendance already recorded on this date";
        if (msg.contains("UNIQUE constraint failed: late_fees")) return "Late fee already recorded for this period";
        return msg;
    }
}