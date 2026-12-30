package service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public class LateFeeService {
    private static final int GRACE_DAYS = 7;
    private static final double FEE_PER_DAY = 1.0;
    private static final double MAX_FEE = 30.0;

    /** Days between the due date and the day it was settled (or today if still unpaid). */
    public int daysLate(LocalDate dueDate, LocalDate paidOn, LocalDate today) {
        LocalDate end = paidOn != null && paidOn.isBefore(today) ? paidOn : today;
        return (int) Math.max(0, ChronoUnit.DAYS.between(dueDate, end));
    }

    public double calculateLateFee(int daysLate) {
        if (daysLate <= GRACE_DAYS) {
            return 0.0;
        }
        double fee = (daysLate - GRACE_DAYS) * FEE_PER_DAY;
        if (fee > MAX_FEE) {
            return MAX_FEE;
        }
        return fee;
    }
}
