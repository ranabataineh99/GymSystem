package model;

import java.time.LocalDate;

public class Subscription {
    private LocalDate endDate;

    public Subscription(LocalDate endDate) {
        this.endDate = endDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }
}