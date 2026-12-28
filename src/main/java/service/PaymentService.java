
package service;

import model.Payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PaymentService {

    private final List<Payment> payments = new ArrayList<>();

    public enum PaymentStatus {
        UNPAID,
        PARTIALLY_PAID,
        PAID
    }

    // Compatibility with the old Main.java.
    // Payments without a subscription ID are not allowed.
    @Deprecated
    public String recordPayment(
            double planPrice,
            double amount,
            LocalDate date
    ) {
        throw new IllegalArgumentException(
                "Subscription ID is required"
        );
    }

    // Records a partial or full payment for a specific subscription.
    public String recordPayment(
            int subscriptionId,
            double finalPrice,
            double amount,
            LocalDate date
    ) {
        if (subscriptionId <= 0) {
            throw new IllegalArgumentException(
                    "Invalid subscription ID"
            );
        }

        if (!Double.isFinite(finalPrice) || finalPrice <= 0) {
            throw new IllegalArgumentException(
                    "Invalid final price"
            );
        }

        if (!Double.isFinite(amount) || amount <= 0) {
            throw new IllegalArgumentException(
                    "Payment amount must be greater than zero"
            );
        }

        if (date == null) {
            throw new IllegalArgumentException(
                    "Payment date cannot be null"
            );
        }

        BigDecimal price = money(finalPrice);
        BigDecimal paymentAmount = money(amount);

        if (paymentAmount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Payment amount must be at least 0.01"
            );
        }

        BigDecimal totalPaid = money(getTotalPaid(subscriptionId));
        BigDecimal remaining = price.subtract(totalPaid);

        if (remaining.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException(
                    "Subscription is already fully paid"
            );
        }

        if (paymentAmount.compareTo(remaining) > 0) {
            throw new IllegalArgumentException(
                    "Payment amount cannot exceed remaining balance"
            );
        }

        payments.add(
                new Payment(subscriptionId, paymentAmount.doubleValue(), date)
        );

        return "Payment recorded successfully";
    }

    public double getTotalPaid(int subscriptionId) {
        BigDecimal total = BigDecimal.ZERO;

        for (Payment payment : payments) {
            if (payment.getSubscriptionId() == subscriptionId) {
                total = total.add(
                        money(payment.getAmount())
                );
            }
        }

        return total.doubleValue();
    }

    public double getRemainingBalance(
            int subscriptionId,
            double finalPrice
    ) {
        if (!Double.isFinite(finalPrice) || finalPrice < 0) {
            throw new IllegalArgumentException(
                    "Invalid final price"
            );
        }

        BigDecimal remaining = money(finalPrice)
                .subtract(money(getTotalPaid(subscriptionId)));

        return Math.max(0.0, remaining.doubleValue());
    }

    public PaymentStatus getPaymentStatus(
            int subscriptionId,
            double finalPrice
    ) {
        double totalPaid = getTotalPaid(subscriptionId);
        double remaining = getRemainingBalance(
                subscriptionId, finalPrice
        );

        if (totalPaid == 0) {
            return PaymentStatus.UNPAID;
        }

        if (remaining == 0) {
            return PaymentStatus.PAID;
        }

        return PaymentStatus.PARTIALLY_PAID;
    }

    public boolean isFullyPaid(
            int subscriptionId,
            double finalPrice
    ) {
        return getPaymentStatus(subscriptionId, finalPrice)
                == PaymentStatus.PAID;
    }

    public List<Payment> getPayments() {
        return Collections.unmodifiableList(payments);
    }

    private BigDecimal money(double amount) {
        return BigDecimal.valueOf(amount)
                .setScale(2, RoundingMode.HALF_UP);
    }
}
