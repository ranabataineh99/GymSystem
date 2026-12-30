package service;

import model.Member;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

public class NotificationService {

    public record Candidate(int subscriptionId, int memberId, String memberName,
                            LocalDate endDate, boolean cancelled) {
    }

    public record ExpiryNotice(int subscriptionId, int memberId, String memberName,
                               LocalDate endDate, int daysLeft) {
    }

    public boolean shouldNotifyBeforeExpiry(Member member, int daysRemaining) {
        if (member == null) {
            throw new IllegalArgumentException("Member must exist");
        }
        return daysRemaining >= 0 && daysRemaining <= 7;
    }

    /** Identifies one alert: a renewed subscription has a new end date, so it can alert again. */
    public static String key(int subscriptionId, LocalDate endDate) {
        return subscriptionId + "|" + endDate;
    }

    /** Dismissing "expiring soon" must not hide the later "ended" notice. */
    public static String endedKey(int subscriptionId, LocalDate endDate) {
        return subscriptionId + "|ended:" + endDate;
    }

    /**
     * At most one notice per member, based on the member's latest non-cancelled subscription,
     * so cancelled and already-replaced subscriptions never alert. A negative daysLeft means
     * the subscription has ended, which is shown as a different notice.
     */
    public List<ExpiryNotice> expiryNotices(List<Candidate> candidates, LocalDate today, Set<String> dismissed) {
        Map<Integer, Candidate> latest = new HashMap<>();
        for (Candidate c : candidates) {
            if (!c.cancelled()) {
                latest.merge(c.memberId(), c, (a, b) -> b.endDate().isAfter(a.endDate()) ? b : a);
            }
        }
        List<ExpiryNotice> notices = new ArrayList<>();
        for (Candidate c : latest.values()) {
            int days = (int) ChronoUnit.DAYS.between(today, c.endDate());
            String key = days < 0 ? endedKey(c.subscriptionId(), c.endDate()) : key(c.subscriptionId(), c.endDate());
            if (days <= 7 && !dismissed.contains(key)) {
                notices.add(new ExpiryNotice(c.subscriptionId(), c.memberId(), c.memberName(), c.endDate(), days));
            }
        }
        notices.sort(Comparator.comparing(ExpiryNotice::endDate).thenComparing(ExpiryNotice::memberId));
        return notices;
    }
}
