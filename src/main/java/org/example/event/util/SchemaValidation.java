package org.example.event.util;

import java.math.BigDecimal;
import java.time.LocalTime;

public final class SchemaValidation {
    private static final BigDecimal LIMIT = new BigDecimal("9999999999.99");

    private SchemaValidation() {}

    public static BigDecimal money(String text) {
        if (text == null || !text.strip().matches("[0-9]{1,10}(\\.[0-9]{1,2})?")) {
            throw new IllegalArgumentException("Enter an amount with up to 10 whole digits and two decimal places.");
        }
        return money(new BigDecimal(text.strip()));
    }

    public static BigDecimal money(BigDecimal value) {
        if (value == null || value.signum() < 0 || value.compareTo(LIMIT) > 0 || value.stripTrailingZeros().scale() > 2) {
            throw new IllegalArgumentException("Enter a non-negative amount within numeric(12,2).");
        }
        return value;
    }

    public static String required(String value, String label) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Enter " + label + ".");
        return value.strip();
    }

    public static LocalTime time(String text) {
        try {
            return LocalTime.parse(text.strip());
        } catch (java.time.format.DateTimeParseException exception) {
            throw new IllegalArgumentException("Enter times in HH:mm format.");
        }
    }

    public static void timeRange(LocalTime start, LocalTime end) {
        if (start == null || end == null || !end.isAfter(start)) {
            throw new IllegalArgumentException("End time must be after start time.");
        }
    }
}
