package service;

import model.Payment;

import java.util.List;

public class ReportService {

    public double monthlyRevenue(List<Payment> payments, int month, int year) {
        if (payments == null) {
            throw new IllegalArgumentException("Payments list is required");
        }
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("Month must be between 1 and 12");
        }
        double total = 0;
        for (Payment payment : payments) {
            if (payment.getDate().getMonthValue() == month
                    && payment.getDate().getYear() == year) {
                total += payment.getAmount();
            }
        }
        return total;
    }
}