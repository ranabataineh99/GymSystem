package db;

import service.DiscountService.StudentType;
import service.DiscountService.VerificationStatus;
import java.sql.*;

/** Student self-declaration. The old student_verifications table is left untouched. */
public class StudentVerifications {

    public static VerificationStatus status(StudentType type, boolean confirmed) {
        return confirmed && type != StudentType.NONE ? VerificationStatus.DECLARED : VerificationStatus.PENDING;
    }

    public static void saveDeclaration(Connection c, int memberId, int subscriptionId,
                                       StudentType type, boolean confirmed) throws SQLException {
        if (status(type, confirmed) != VerificationStatus.DECLARED) return;
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO student_declarations(member_id, subscription_id, student_type, status, declared_at) "
                        + "VALUES (?, ?, ?, 'DECLARED', datetime('now'))")) {
            ps.setInt(1, memberId);
            ps.setInt(2, subscriptionId);
            ps.setString(3, type.name());
            ps.executeUpdate();
        }
    }
}
