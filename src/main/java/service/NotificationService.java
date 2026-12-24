package service;

import model.Member;

public class NotificationService {

    public boolean shouldNotifyBeforeExpiry(Member member, int daysRemaining) {
        if (member == null) {
            throw new IllegalArgumentException("Member must exist");
        }
        return daysRemaining >= 0 && daysRemaining <= 7;
    }
}