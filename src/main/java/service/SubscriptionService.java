package service;

import model.Subscription;

import java.time.LocalDate;

public class SubscriptionService {
    private static final int MIN_MONTHS = 1;
    private static final int MAX_MONTHS = 12;
    private static final int GRACE_DAYS = 7;

    public String renewSubscription(Subscription subscription, int months, LocalDate today) {
        if (subscription == null) {
            throw new IllegalArgumentException("Subscription not found");
        }
        if (months < MIN_MONTHS || months > MAX_MONTHS) {
            throw new IllegalArgumentException("Months must be between 1 and 12");
        }
        LocalDate lastAllowedDate = subscription.getEndDate().plusDays(GRACE_DAYS);
        if (today.isAfter(lastAllowedDate)) {
            throw new IllegalArgumentException("Subscription expired, please subscribe again");
        }
        subscription.setEndDate(subscription.getEndDate().plusMonths(months));
        return "Subscription renewed";
    }
}