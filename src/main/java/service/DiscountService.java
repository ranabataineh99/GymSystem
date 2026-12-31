
package service;

import java.math.BigDecimal;
import java.math.RoundingMode;

public class DiscountService {

    private static final int LONG_TERM_MONTHS = 6;
    private static final int LONG_TERM_PERCENT = 10;
    private static final int STUDENT_PERCENT = 20;

    public enum StudentType {
        UNIVERSITY,
        TAWJIHI,
        NONE
    }

    public enum VerificationStatus {
        PENDING,
        VERIFIED,
        REJECTED,
        DECLARED
    }

    // Requirement 12:
    // 10% discount for subscriptions lasting 6 months or more.
    public int longTermDiscountPercent(int durationMonths) {
        if (durationMonths < 0) {
            throw new IllegalArgumentException(
                    "Duration cannot be negative"
            );
        }

        return durationMonths >= LONG_TERM_MONTHS
                ? LONG_TERM_PERCENT
                : 0;
    }

    // Requirement 13:
    // 20% discount for self-declared university or Tawjihi students only.
    public int studentDiscountPercent(
            StudentType studentType,
            VerificationStatus status
    ) {
        if (studentType == null || status == null) {
            throw new IllegalArgumentException(
                    "Student type and verification status are required"
            );
        }

        boolean eligibleStudent =
                studentType == StudentType.UNIVERSITY
                        || studentType == StudentType.TAWJIHI;

        return eligibleStudent && (status == VerificationStatus.DECLARED
                || status == VerificationStatus.VERIFIED) // VERIFIED: legacy records
                ? STUDENT_PERCENT
                : 0;
    }

    // Requirement 14:
    // Apply the highest eligible discount only.
    public int highestDiscountPercent(
            int durationMonths,
            StudentType studentType,
            VerificationStatus status
    ) {
        return Math.max(
                longTermDiscountPercent(durationMonths),
                studentDiscountPercent(studentType, status)
        );
    }

    // Backward compatibility with old Main.java.
    // Age alone never grants a student discount.
    @Deprecated
    public int studentDiscountPercent(int age) {
        return 0;
    }

    // Backward compatibility with old Main.java.
    @Deprecated
    public int highestDiscountPercent(int durationMonths, int age) {
        return longTermDiscountPercent(durationMonths);
    }

    // Calculate final price after discount.
    public double finalPrice(
            double basePrice,
            int discountPercent
    ) {
        if (!Double.isFinite(basePrice) || basePrice < 0) {
            throw new IllegalArgumentException(
                    "Invalid base price"
            );
        }

        if (discountPercent < 0 || discountPercent > 100) {
            throw new IllegalArgumentException(
                    "Invalid discount percentage"
            );
        }

        BigDecimal price = BigDecimal.valueOf(basePrice);

        BigDecimal discountFactor = BigDecimal.valueOf(
                100 - discountPercent
        ).divide(BigDecimal.valueOf(100));

        return price.multiply(discountFactor)
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
    }
}
