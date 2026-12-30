package model;

import java.time.LocalDate;

/** One scheduled payment of a subscription. */
public record Installment(int seq, LocalDate dueDate, double amount) {
}
