package db;

import io.javalin.Javalin;
import io.javalin.http.UploadedFile;
import service.DiscountService.StudentType;

import java.sql.*;
import java.util.*;

/** R13: student proof upload, review, and the stored result used by enrollment (R14). */
public class StudentVerifications {
    private static final int MAX_BYTES = 5 * 1024 * 1024;

    public static void register(Javalin app) {
        try (Connection c = Database.connect(); Statement st = c.createStatement()) {
            st.execute("CREATE TABLE IF NOT EXISTS student_verifications ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, member_id INTEGER NOT NULL REFERENCES members(id), "
                    + "student_type TEXT NOT NULL, status TEXT NOT NULL DEFAULT 'PENDING', "
                    + "file_type TEXT NOT NULL, document BLOB NOT NULL)");
            for (String col : new String[]{"submitted_at", "reviewed_at", "reject_reason"}) {
                try {
                    st.execute("ALTER TABLE student_verifications ADD COLUMN " + col + " TEXT");
                } catch (SQLException ignored) {
                    // Column already exists
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to create student_verifications", e);
        }

        app.post("/api/student-requests", ctx -> {
            UploadedFile file = ctx.uploadedFile("file");
            String type = Objects.toString(ctx.formParam("studentType"), "");
            if (file == null || file.size() == 0 || file.size() > MAX_BYTES
                    || !(type.equals("UNIVERSITY") || type.equals("TAWJIHI"))) {
                ctx.status(400).json(Map.of("ok", false, "message", "Choose a student type and a file up to 5 MB"));
                return;
            }
            byte[] data = file.content().readAllBytes();
            String mime = detect(data);
            if (mime == null) {
                ctx.status(400).json(Map.of("ok", false, "message", "Only PDF, JPG or PNG files are accepted"));
                return;
            }
            try (Connection c = Database.connect(); PreparedStatement ps = c.prepareStatement(
                    "INSERT INTO student_verifications(member_id, student_type, file_type, document, submitted_at) "
                            + "SELECT id, ?, ?, ?, datetime('now') FROM members WHERE id = ? AND deleted = 0 AND NOT EXISTS "
                            + "(SELECT 1 FROM student_verifications WHERE member_id = members.id AND status = 'PENDING')")) {
                ps.setString(1, type);
                ps.setString(2, mime);
                ps.setBytes(3, data);
                ps.setString(4, ctx.formParam("memberId"));
                boolean ok = ps.executeUpdate() == 1;
                ctx.status(ok ? 200 : 400).json(Map.of("ok", ok, "message", ok ? "Request sent for review" : "Member not found, or a request is already pending"));
            }
        });

        app.get("/api/student-requests", ctx -> {
            List<Map<String, Object>> list = new ArrayList<>();
            try (Connection c = Database.connect(); Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT v.id, v.member_id, v.student_type, v.status, m.name, COALESCE(m.email, ''), COALESCE(v.submitted_at, ''), COALESCE(v.reject_reason, '') FROM student_verifications v JOIN members m ON m.id = v.member_id WHERE m.deleted = 0 ORDER BY v.id DESC")) {
                while (rs.next()) {
                    list.add(Map.of("id", rs.getInt(1), "memberId", rs.getInt(2), "type", rs.getString(3), "status", rs.getString(4),
                            "name", rs.getString(5), "email", rs.getString(6),
                            "submittedAt", rs.getString(7), "reason", rs.getString(8)));
                }
            }
            ctx.json(list);
        });

        app.get("/api/student-requests/{id}/file", ctx -> {
            try (Connection c = Database.connect(); PreparedStatement ps = c.prepareStatement(
                    "SELECT file_type, document FROM student_verifications WHERE id = ?")) {
                ps.setString(1, ctx.pathParam("id"));
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) ctx.contentType(rs.getString(1)).result(rs.getBytes(2));
                    else ctx.status(404);
                }
            }
        });

        app.post("/api/student-requests/{id}/{decision}", ctx -> {
            String status = switch (ctx.pathParam("decision")) {
                case "approve" -> "VERIFIED";
                case "reject" -> "REJECTED";
                default -> null;
            };
            if (status == null) { ctx.status(404); return; }
            String reason = Objects.toString(ctx.formParam("reason"), "").trim();
            if (status.equals("REJECTED") && reason.isEmpty()) {
                ctx.status(400).json(Map.of("ok", false, "message", "Enter a rejection reason"));
                return;
            }
            try (Connection c = Database.connect(); PreparedStatement ps = c.prepareStatement(
                    "UPDATE student_verifications SET status = ?, reviewed_at = datetime('now'), reject_reason = ? WHERE id = ? AND status = 'PENDING'")) {
                ps.setString(1, status);
                ps.setString(2, status.equals("REJECTED") ? reason : null);
                ps.setString(3, ctx.pathParam("id"));
                boolean ok = ps.executeUpdate() == 1;
                ctx.status(ok ? 200 : 400).json(Map.of("ok", ok, "message", ok ? "Request " + status.toLowerCase() : "Request already reviewed"));
            }
        });
    }

    public static StudentType verifiedType(Connection c, int memberId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT student_type FROM student_verifications WHERE member_id = ? AND status = 'VERIFIED' ORDER BY id DESC LIMIT 1")) {
            ps.setInt(1, memberId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? StudentType.valueOf(rs.getString(1)) : StudentType.NONE;
            }
        }
    }

    private static String detect(byte[] d) {
        if (d.length < 4) return null;
        if (d[0] == '%' && d[1] == 'P' && d[2] == 'D' && d[3] == 'F') return "application/pdf";
        if (d[0] == (byte) 0x89 && d[1] == 'P' && d[2] == 'N' && d[3] == 'G') return "image/png";
        if (d[0] == (byte) 0xFF && d[1] == (byte) 0xD8) return "image/jpeg";
        return null;
    }
}
