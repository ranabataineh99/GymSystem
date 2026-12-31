package service;

import model.Promotion;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;

/** Picks the single highest discount in JOD. Discounts are never combined. */
public class PromotionService {
    private final DiscountService discounts = new DiscountService();

    public record Applied(String source, String name, String type, double value,
                          double amount, double finalPrice, Integer promotionId) {}

    public Applied best(double basePrice, int months, DiscountService.StudentType student,
                        DiscountService.VerificationStatus status, List<Promotion> promotions, LocalDate date) {
        discounts.finalPrice(basePrice, 0); // validates the price
        Applied best = new Applied("NONE", "None", "PERCENTAGE", 0, 0, money(basePrice).doubleValue(), null);
        best = higher(best, percent(basePrice, "LONG_TERM", "Long-term (6+ mo)",
                discounts.longTermDiscountPercent(months)));
        best = higher(best, percent(basePrice, "STUDENT", "Student (declared)",
                discounts.studentDiscountPercent(student, status)));
        for (Promotion p : promotions) {
            if (!p.isApplicable(date)) continue;
            BigDecimal off = p.type() == Promotion.Type.FIXED ? BigDecimal.valueOf(p.value())
                    : money(basePrice).multiply(BigDecimal.valueOf(p.value())).movePointLeft(2);
            best = higher(best, applied(basePrice, "PROMOTION", p.name(), p.type().name(), p.value(), off, p.id()));
        }
        return best;
    }

    private Applied percent(double base, String source, String name, int pct) {
        BigDecimal off = money(base).multiply(BigDecimal.valueOf(pct)).movePointLeft(2);
        return applied(base, source, name, "PERCENTAGE", pct, off, null);
    }

    private Applied applied(double base, String source, String name, String type, double value,
                            BigDecimal off, Integer id) {
        BigDecimal price = money(base);
        BigDecimal finalPrice = price.subtract(off).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        return new Applied(source, name, type, value, price.subtract(finalPrice).doubleValue(),
                finalPrice.doubleValue(), id);
    }

    private static Applied higher(Applied a, Applied b) { return b.amount() > a.amount() ? b : a; }

    private static BigDecimal money(double v) { return BigDecimal.valueOf(v).setScale(2, RoundingMode.HALF_UP); }
}
