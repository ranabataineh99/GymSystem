package service;

public class LateFeeService {
    private static final int GRACE_DAYS = 7;
    private static final double FEE_PER_DAY = 1.0;
    private static final double MAX_FEE = 30.0;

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
