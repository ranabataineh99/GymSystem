
package service;

import model.Subscription;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public class CancellationService {

    private static final int REFUND_WINDOW_DAYS = 3;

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

        if (elapsedDays <= REFUND_WINDOW_DAYS) {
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
