package db;

import java.time.LocalDate;

/** What is needed to add a schedule to a subscription created before schedules existed. */
public record LegacySubscription(LocalDate start, LocalDate end, double price, int months) {
    /** End of the period the price pays for: the plan's months, without renewals. */
    public LocalDate planEnd() {
        LocalDate byPlan = start().plusMonths(months());
        return byPlan.isBefore(end()) ? byPlan : end();
    }
}
