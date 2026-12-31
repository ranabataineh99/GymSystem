package model;

import java.time.LocalDate;

/** A discount created by staff. It never repeats: it is valid between its two dates only. */
public record Promotion(int id, String name, String description, Type type, double value,
                        LocalDate startDate, LocalDate endDate, boolean active) {

    public enum Type { PERCENTAGE, FIXED }

    public Promotion {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Discount name is required");
        if (type == null) throw new IllegalArgumentException("Discount type is required");
        if (!Double.isFinite(value) || value <= 0) throw new IllegalArgumentException("Discount value must be positive");
        if (type == Type.PERCENTAGE && value > 100) throw new IllegalArgumentException("Percentage cannot exceed 100");
        if (startDate == null || endDate == null || endDate.isBefore(startDate))
            throw new IllegalArgumentException("End date cannot be before start date");
    }

    public boolean isApplicable(LocalDate date) {
        return active && !date.isBefore(startDate) && !date.isAfter(endDate);
    }
}
