package db;

import java.time.LocalDate;

/** What is needed to add a schedule to a subscription created before schedules existed. */
public record LegacySubscription(LocalDate start, LocalDate end, double price, int months) {
}
