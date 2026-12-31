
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
        WEEKLY(0),
        EVERY_2_WEEKS(0),
        EVERY_3_WEEKS(0),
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
        if (frequency != Frequency.ONE_TIME && frequency.months == 0) {
            throw new IllegalArgumentException("Weekly schedules are created automatically at enrollment");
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

    /** Like buildSchedule, but every due date must stay out of the last 7 days of the subscription. */
    public List<Installment> buildSchedule(double total, int durationMonths, Frequency frequency,
                                           LocalDate firstDue, LocalDate end) {
        List<Installment> schedule = buildSchedule(total, durationMonths, frequency, firstDue);
        LocalDate latest = end.minusDays(7);
        if (schedule.get(schedule.size() - 1).dueDate().isAfter(latest)) {
            throw new IllegalArgumentException("All due dates must be on or before " + latest
                    + ": choose an earlier first due date or fewer installments");
        }
        return schedule;
    }

    public static final int INITIAL_PERCENT = 5;
    private static final int GRACE_DAYS = 7;

    /** 5% of the price after discounts. */
    public double initialPayment(double finalPrice) {
        if (!Double.isFinite(finalPrice) || finalPrice <= 0) {
            throw new IllegalArgumentException("Invalid final price");
        }
        return money(finalPrice).multiply(BigDecimal.valueOf(INITIAL_PERCENT))
                .movePointLeft(2).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public Frequency frequencyFor(int durationMonths) {
        return switch (durationMonths) {
            case 1 -> Frequency.WEEKLY;
            case 2 -> Frequency.EVERY_2_WEEKS;
            case 3 -> Frequency.EVERY_3_WEEKS;
            default -> Frequency.MONTHLY;
        };
    }

    /**
     * Installment 0 is the initial payment, due on the enrollment date. The rest is split equally
     * over due dates that stay out of the last 7 days; the last installment absorbs rounding.
     */
    public List<Installment> buildAutoSchedule(double total, int durationMonths, LocalDate start,
                                               LocalDate end, LocalDate enrolledOn) {
        if (durationMonths < 1) {
            throw new IllegalArgumentException("Invalid plan duration");
        }
        long initial = Math.round(initialPayment(total) * 100);
        long rest = Math.round(total * 100) - initial;
        Frequency frequency = frequencyFor(durationMonths);
        List<LocalDate> dates = new ArrayList<>();
        for (int k = 1; ; k++) {
            LocalDate due = switch (frequency) {
                case WEEKLY -> start.plusWeeks(k);
                case EVERY_2_WEEKS -> start.plusWeeks(2L * k);
                case EVERY_3_WEEKS -> start.plusWeeks(3L * k);
                default -> start.plusMonths(k);
            };
            if (due.isAfter(end.minusDays(7))) break;
            dates.add(due);
        }
        if (initial <= 0 || dates.isEmpty() || rest / dates.size() <= 0) {
            throw new IllegalArgumentException("Price is too small to split into installments");
        }
        List<Installment> schedule = new ArrayList<>();
        schedule.add(new Installment(0, enrolledOn, initial / 100.0));
        long each = rest / dates.size();
        for (int i = 0; i < dates.size(); i++) {
            long cents = i == dates.size() - 1 ? rest - each * i : each;
            schedule.add(new Installment(i + 1, dates.get(i), cents / 100.0));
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
                    : today.isAfter(installment.dueDate().plusDays(GRACE_DAYS)) ? PaymentStatus.OVERDUE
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
