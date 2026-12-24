
package model;

import java.time.LocalDate;

public class Subscription {
    private LocalDate startDate;
    private LocalDate endDate;
    private double amountPaid;
    private boolean cancelled;

    // Original constructor - preserved for existing functionality
    public Subscription(LocalDate endDate) {
        this.endDate = endDate;
    }

    // Constructor for cancellation functionality
    public Subscription(LocalDate startDate, LocalDate endDate, double amountPaid) {
        this.startDate = startDate;
        this.endDate = endDate;
        this.amountPaid = amountPaid;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public double getAmountPaid() {
        return amountPaid;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }
}
