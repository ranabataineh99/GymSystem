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

    private final java.time.LocalDate today = java.time.LocalDate.of(2027, 1, 1);

    private NotificationService.Candidate sub(int id, int member, int days, boolean cancelled) {
        return new NotificationService.Candidate(id, member, "M" + member, today.plusDays(days), cancelled);
    }

    @Test
    @DisplayName("Cancelled and far-off subscriptions never alert")
    void noExpiredOrCancelled() {
        var list = java.util.List.of(sub(2, 2, -3, true), sub(3, 3, 8, false));
        assertTrue(service.expiryNotices(list, today, java.util.Set.of()).isEmpty());
    }

    @Test
    @DisplayName("Ended subscription alerts, even after the expiring-soon notice was dismissed")
    void ended() {
        var seen = java.util.Set.of(NotificationService.key(1, today.minusDays(3)));
        var notices = service.expiryNotices(java.util.List.of(sub(1, 1, -3, false)), today, seen);
        assertEquals(-3, notices.get(0).daysLeft());
        var gone = java.util.Set.of(NotificationService.endedKey(1, today.minusDays(3)));
        assertTrue(service.expiryNotices(java.util.List.of(sub(1, 1, -3, false)), today, gone).isEmpty());
    }

    @Test
    @DisplayName("One notice per member, none if a later subscription exists")
    void noDuplicates() {
        var list = java.util.List.of(sub(1, 1, 3, false), sub(2, 1, 60, false), sub(3, 2, 2, false));
        var notices = service.expiryNotices(list, today, java.util.Set.of());
        assertEquals(1, notices.size());
        assertEquals(3, notices.get(0).subscriptionId());
    }

    @Test
    @DisplayName("Dismissed notice stays hidden until the end date changes")
    void dismissed() {
        var seen = java.util.Set.of(NotificationService.key(1, today.plusDays(3)));
        assertTrue(service.expiryNotices(java.util.List.of(sub(1, 1, 3, false)), today, seen).isEmpty());
        assertEquals(1, service.expiryNotices(java.util.List.of(sub(1, 1, 4, false)), today, seen).size());
    }

    @org.junit.jupiter.api.Test
    void onlyTheLatestSubscriptionOfAMemberAlerts() {
        java.time.LocalDate today = java.time.LocalDate.of(2027, 1, 10);
        NotificationService service = new NotificationService();
        var later = new NotificationService.Candidate(2, 1, "Ali", today.plusDays(5), false);
        var earlier = new NotificationService.Candidate(1, 1, "Ali", today.plusDays(2), false);
        var cancelled = new NotificationService.Candidate(3, 1, "Ali", today.plusDays(1), true);
        var notices = service.expiryNotices(
                java.util.List.of(later, earlier, cancelled), today, java.util.Set.of());
        org.junit.jupiter.api.Assertions.assertEquals(1, notices.size());
        org.junit.jupiter.api.Assertions.assertEquals(2, notices.get(0).subscriptionId());
        org.junit.jupiter.api.Assertions.assertTrue(service.expiryNotices(java.util.List.of(later), today,
                java.util.Set.of(NotificationService.key(2, later.endDate()))).isEmpty());
    }
}
