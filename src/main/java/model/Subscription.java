
package model;

import java.time.LocalDate;

public class Subscription {

    private int id;
    private int memberId;
    private int planId;

    private LocalDate startDate;
    private LocalDate endDate;

    private double finalPrice;
    private double amountPaid;

    private boolean cancelled;
    private LocalDate cancellationDate;
    private double refundAmount;

    // Original constructor - preserved for existing functionality.
    public Subscription(LocalDate endDate) {
        this.endDate = endDate;
    }

    // Constructor used by cancellation functionality.
    public Subscription(
            LocalDate startDate,
            LocalDate endDate,
            double amountPaid
    ) {
        this.startDate = startDate;
        this.endDate = endDate;
        this.amountPaid = amountPaid;
    }

    // Constructor for a complete subscription.
    public Subscription(
            int id,
            int memberId,
            int planId,
            LocalDate startDate,
            LocalDate endDate,
            double finalPrice,
            double amountPaid
    ) {
        this.id = id;
        this.memberId = memberId;
        this.planId = planId;
        this.startDate = startDate;
        this.endDate = endDate;
        this.finalPrice = finalPrice;
        this.amountPaid = amountPaid;
    }

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public int getMemberId() {
        return memberId;
    }

    public void setMemberId(int memberId) {
        this.memberId = memberId;
    }

    public int getPlanId() {
        return planId;
    }

    public void setPlanId(int planId) {
        this.planId = planId;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public double getFinalPrice() {
        return finalPrice;
    }

    public void setFinalPrice(double finalPrice) {
        this.finalPrice = finalPrice;
    }

    public double getAmountPaid() {
        return amountPaid;
    }

    public void setAmountPaid(double amountPaid) {
        this.amountPaid = amountPaid;
    }

    public double getRemainingBalance() {
        return Math.max(0.0, finalPrice - amountPaid);
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public void setCancelled(boolean cancelled) {
        this.cancelled = cancelled;
    }

    public LocalDate getCancellationDate() {
        return cancellationDate;
    }

    public void setCancellationDate(LocalDate cancellationDate) {
        this.cancellationDate = cancellationDate;
    }

    public double getRefundAmount() {
        return refundAmount;
    }

    public void setRefundAmount(double refundAmount) {
        this.refundAmount = refundAmount;
    }
}
