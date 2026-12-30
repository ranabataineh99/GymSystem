
package service;

import model.Installment;
import model.Payment;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public class PaymentService {

    private final List<Payment> payments = new ArrayList<>();

    public enum PaymentStatus {
        UNPAID,
        PARTIALLY_PAID,
        PAID,
        OVERDUE
    }

    public enum Frequency {
        ONE_TIME(0),
        MONTHLY(1),
        QUARTERLY(3);

        private final int months;

        Frequency(int months) {
            this.months = months;
        }
    }

    /** paidOn is the date the installment was fully settled, or null. */
    public record InstallmentState(Installment installment, double paid, LocalDate paidOn, PaymentStatus status) {
        public double remaining() {
            return Math.round((installment.amount() - paid) * 100) / 100.0;
        }
    }

    /**
     * Splits the price into installments. Each one is proportional to the months it covers
     * (a 4-month plan paid quarterly is 3/4 then 1/4); the last one absorbs rounding.
     */
    public List<Installment> buildSchedule(double total, int durationMonths, Frequency frequency,
                                           LocalDate firstDue) {
        if (!Double.isFinite(total) || total <= 0) {
            throw new IllegalArgumentException("Invalid final price");
        }
        if (durationMonths < 1) {
            throw new IllegalArgumentException("Invalid plan duration");
        }
        if (frequency == null) {
            throw new IllegalArgumentException("Choose a payment frequency");
        }
        if (firstDue == null) {
            throw new IllegalArgumentException("Choose the first due date");
        }
        int step = frequency == Frequency.ONE_TIME ? durationMonths : frequency.months;
        int count = (durationMonths + step - 1) / step;
        long totalCents = Math.round(total * 100);
        long used = 0;
        List<Installment> schedule = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            long cents = i == count - 1
                    ? totalCents - used
                    : totalCents * step / durationMonths;
            if (cents <= 0) {
                throw new IllegalArgumentException("Price is too small to split into installments");
            }
            used += cents;
            // Always count from the first date, so 31 Jan -> 28 Feb -> 31 Mar
            schedule.add(new Installment(i + 1, firstDue.plusMonths((long) i * step), cents / 100.0));
        }
        return schedule;
    }

    /** Applies payments, oldest first, to installments, oldest first. */
    public List<InstallmentState> allocate(List<Installment> schedule, List<Payment> received, LocalDate today) {
        List<Payment> ordered = new ArrayList<>(received);
        ordered.sort(Comparator.comparing(Payment::getDate));
        List<InstallmentState> states = new ArrayList<>();
        int next = 0;
        long available = 0;
        LocalDate lastDate = null;
        for (Installment installment : schedule) {
            long needed = Math.round(installment.amount() * 100);
            long paid = 0;
            while (paid < needed) {
                if (available == 0) {
                    if (next == ordered.size()) break;
                    Payment p = ordered.get(next++);
                    available = Math.round(p.getAmount() * 100);
                    lastDate = p.getDate();
                }
                long take = Math.min(available, needed - paid);
                paid += take;
                available -= take;
            }
            boolean settled = paid == needed;
            PaymentStatus status = settled ? PaymentStatus.PAID
                    : today.isAfter(installment.dueDate()) ? PaymentStatus.OVERDUE
                    : paid > 0 ? PaymentStatus.PARTIALLY_PAID
                    : PaymentStatus.UNPAID;
            states.add(new InstallmentState(installment, paid / 100.0, settled ? lastDate : null, status));
        }
        return states;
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
