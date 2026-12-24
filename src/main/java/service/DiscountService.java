package service;

public class DiscountService {
    private static final int LONG_TERM_MONTHS = 6;
    private static final int LONG_TERM_PERCENT = 10;
    private static final int STUDENT_AGE_LIMIT = 25;
    private static final int STUDENT_PERCENT = 20;

    // Requirement 12: 10% when the plan lasts 6 months or more.
    public int longTermDiscountPercent(int durationMonths) {
        if (durationMonths >= LONG_TERM_MONTHS) {
            return LONG_TERM_PERCENT;
        }
        return 0;
    }

    // Requirement 13: 20% when the member is younger than 25.
    public int studentDiscountPercent(int age) {
        if (age < STUDENT_AGE_LIMIT) {
            return STUDENT_PERCENT;
        }
        return 0;
    }

    // Requirement 14: only the higher discount is applied, never both.
    public int highestDiscountPercent(int durationMonths, int age) {
        return Math.max(longTermDiscountPercent(durationMonths), studentDiscountPercent(age));
    }

    public double finalPrice(double basePrice, int discountPercent) {
        return Math.round(basePrice * (100 - discountPercent)) / 100.0;
    }
}
