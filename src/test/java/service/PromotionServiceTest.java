package service;

import model.Promotion;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static service.DiscountService.StudentType.*;
import static service.DiscountService.VerificationStatus.*;

class PromotionServiceTest {
    private final PromotionService service = new PromotionService();
    private final LocalDate day = LocalDate.of(2027, 1, 3);

    private Promotion promo(Promotion.Type type, double value, boolean active) {
        return new Promotion(1, "Offer", "", type, value, LocalDate.of(2027, 1, 1), LocalDate.of(2027, 1, 5), active);
    }

    private double price(double base, List<Promotion> p, LocalDate date) {
        return service.best(base, 3, NONE, PENDING, p, date).finalPrice();
    }

    @Test
    void highestDiscountOnly() {
        var a = service.best(100, 6, UNIVERSITY, DECLARED, List.of(promo(Promotion.Type.PERCENTAGE, 25, true)), day);
        assertEquals(75, a.finalPrice());
    }

    @Test
    void fixedComparedInJod() {
        assertEquals(25, price(30, List.of(promo(Promotion.Type.FIXED, 5, true)), day));
        assertEquals(0, price(3, List.of(promo(Promotion.Type.FIXED, 5, true)), day));
    }

    @Test
    void validOnlyInsideDatesAndWhenActive() {
        var p = List.of(promo(Promotion.Type.PERCENTAGE, 15, true));
        assertEquals(85, price(100, p, LocalDate.of(2027, 1, 1)));
        assertEquals(85, price(100, p, LocalDate.of(2027, 1, 5)));
        assertEquals(100, price(100, p, LocalDate.of(2026, 12, 31)));
        assertEquals(100, price(100, p, LocalDate.of(2027, 1, 6)));
        assertEquals(100, price(100, List.of(promo(Promotion.Type.PERCENTAGE, 15, false)), day));
    }

    @Test
    void studentNeedsDeclaration() {
        assertEquals(40, service.best(50, 1, TAWJIHI, DECLARED, List.of(), day).finalPrice());
        assertEquals(50, service.best(50, 1, TAWJIHI, PENDING, List.of(), day).finalPrice());
    }

    @Test
    void rejectsInvalidPromotion() {
        assertThrows(IllegalArgumentException.class, () -> promo(Promotion.Type.PERCENTAGE, 101, true));
    }
}
