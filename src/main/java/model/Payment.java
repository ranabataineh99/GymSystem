package model;

import java.time.LocalDate;

public class Payment {
    private final int subscriptionId;
    private final double amount;
    private final LocalDate date;

    // Backward compatibility with existing code
    public Payment(double amount, LocalDate date) {
        this(0, amount, date);
    }

    public Payment(int subscriptionId, double amount, LocalDate date) {
        if (subscriptionId < 0) {
            throw new IllegalArgumentException("Invalid subscription ID");
        }
        if (!Double.isFinite(amount) || amount <= 0) {
            throw new IllegalArgumentException("Invalid payment amount");
        }
        if (date == null) {
            throw new IllegalArgumentException("Payment date cannot be null");
        }

        this.subscriptionId = subscriptionId;
        this.amount = amount;
        this.date = date;
    }

    public int getSubscriptionId() {
        return subscriptionId;
    }

    public double getAmount() {
        return amount;
    }

    public LocalDate getDate() {
        return date;
    }
}