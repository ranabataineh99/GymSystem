package service;

import model.Member;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

@DisplayName("Req 18: Expiry Notification")
class NotificationServiceTest {

    private final NotificationService service = new NotificationService();
    private final Member member = new Member("Lina", 24);

    @Test
    @DisplayName("Null member throws exception")
    void nullMember() {
        assertThrows(IllegalArgumentException.class,
                () -> service.shouldNotifyBeforeExpiry(null, 3));
    }

    @Test
    @DisplayName("BVA: -1 days remaining returns false")
    void minusOneDayReturnsFalse() {
        assertFalse(service.shouldNotifyBeforeExpiry(member, -1));
    }

    @Test
    @DisplayName("BVA: 0 days remaining returns true")
    void zeroDaysReturnsTrue() {
        assertTrue(service.shouldNotifyBeforeExpiry(member, 0));
    }

    @Test
    @DisplayName("BVA: 7 days remaining returns true")
    void sevenDaysReturnsTrue() {
        assertTrue(service.shouldNotifyBeforeExpiry(member, 7));
    }

    @Test
    @DisplayName("BVA: 8 days remaining returns false")
    void eightDaysReturnsFalse() {
        assertFalse(service.shouldNotifyBeforeExpiry(member, 8));
    }
}