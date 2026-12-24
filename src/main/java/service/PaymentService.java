package service;

import model.Payment;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PaymentService {
    private final List<Payment> payments = new ArrayList<>();

    public String recordPayment(double planPrice, double amount, LocalDate date) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Payment amount must be greater than zero");
        }
        if (Double.compare(amount, planPrice) != 0) {
            throw new IllegalArgumentException("Payment amount must equal plan price");
        }
        payments.add(new Payment(amount, date));
        return "Payment recorded";
    }

    public List<Payment> getPayments() {
        return Collections.unmodifiableList(payments);
    }
}
