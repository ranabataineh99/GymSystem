package service;

import model.Subscription;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public class CancellationService {
    private static final int REFUND_WINDOW_DAYS = 3;

    // Returns the refund amount: full amount paid within 3 days of the start date, otherwise 0.
    public double cancelSubscription(Subscription subscription, LocalDate cancellationDate) {
        if (subscription == null) {
            throw new IllegalArgumentException("Subscription not found");
        }
        if (subscription.isCancelled()) {
            throw new IllegalArgumentException("Subscription already cancelled");
        }
        long elapsedDays = ChronoUnit.DAYS.between(subscription.getStartDate(), cancellationDate);
        if (elapsedDays < 0) {
            throw new IllegalArgumentException("Cancellation date cannot be before start date");
        }
        subscription.setCancelled(true);
        if (elapsedDays <= REFUND_WINDOW_DAYS) {
            return subscription.getAmountPaid();
        }
        return 0.0;
    }
}
