package model;

import java.time.LocalDate;

public class Payment {
    private final double amount;
    private final LocalDate date;

    public Payment(double amount, LocalDate date) {
        this.amount = amount;
        this.date = date;
    }

    public double getAmount() {
        return amount;
    }

    public LocalDate getDate() {
        return date;
    }
}