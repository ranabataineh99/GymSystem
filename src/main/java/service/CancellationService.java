
package service;

import model.Subscription;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public class CancellationService {

    private static final int REFUND_WINDOW_DAYS = 3;

    /** Same as below, and also rejects a cancellation date after today. */
    public double cancelSubscription(Subscription subscription, LocalDate cancellationDate, LocalDate today) {
        if (cancellationDate != null && cancellationDate.isAfter(today)) {
            throw new IllegalArgumentException("Cancellation date cannot be in the future");
        }
        return cancelSubscription(subscription, cancellationDate);
    }

    /**
     * Cancels a subscription and calculates the refund.
     *
     * Full refund:
     * Cancellation must happen within the first 3 calendar days
     * from the subscription start date (including the start date).
     *
     * After the refund window, no refund is provided.
     *
     * The refund is based on the amount actually paid,
     * not the original subscription price.
     */
    public double cancelSubscription(
            Subscription subscription,
            LocalDate cancellationDate
    ) {

        // Validate subscription.
        if (subscription == null) {
            throw new IllegalArgumentException(
                    "Subscription not found"
            );
        }

        // Prevent cancelling the same subscription twice.
        if (subscription.isCancelled()) {
            throw new IllegalArgumentException(
                    "Subscription already cancelled"
            );
        }

        // Validate cancellation date.
        if (cancellationDate == null) {
            throw new IllegalArgumentException(
                    "Cancellation date cannot be null"
            );
        }

        // Validate subscription start date.
        LocalDate startDate = subscription.getStartDate();

        if (startDate == null) {
            throw new IllegalArgumentException(
                    "Subscription start date is required"
            );
        }

        // Validate the amount actually paid.
        double amountPaid = subscription.getAmountPaid();

        if (!Double.isFinite(amountPaid) || amountPaid < 0) {
            throw new IllegalArgumentException(
                    "Amount paid must be a valid non-negative value"
            );
        }

        // Cancellation cannot happen before subscription starts.
        long elapsedDays = ChronoUnit.DAYS.between(
                startDate,
                cancellationDate
        );

        if (elapsedDays < 0) {
            throw new IllegalArgumentException(
                    "Cancellation date cannot be before start date"
            );
        }

        // Calculate refund based on the 3-day refund window.
        BigDecimal refund = BigDecimal.ZERO;

        if (elapsedDays < REFUND_WINDOW_DAYS) { // start day, +1, +2
            refund = BigDecimal.valueOf(amountPaid)
                    .setScale(2, RoundingMode.HALF_UP);
        }

        // Update subscription cancellation information.
        subscription.setCancelled(true);
        subscription.setCancellationDate(cancellationDate);
        subscription.setRefundAmount(refund.doubleValue());

        return refund.doubleValue();
    }
}
