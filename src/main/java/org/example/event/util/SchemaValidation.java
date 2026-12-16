package org.example.event.util;

import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.Locale;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;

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
        return bounded(value.strip(), label, 100);
    }

    public static String address(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Enter an address.");
        return bounded(value.strip(), "Address", 255);
    }

    public static String optional(String value, String label, int max) {
        return value == null || value.isBlank() ? null : bounded(value.strip(), label, max);
    }

    private static String bounded(String value, String label, int max) {
        if (value.codePointCount(0, value.length()) > max)
            throw new IllegalArgumentException(label + " must have at most " + max + " characters.");
        return value;
    }

    public static String email(String value) {
        String email = required(value, "Email").toLowerCase(java.util.Locale.ROOT);
        if (!email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+"))
            throw new IllegalArgumentException("Enter a valid email address.");
        return email;
    }

    public static String phone(String value) {
        String phone = value == null ? "" : value.strip();
        if (!phone.matches("\\+?[0-9 ()-]+") || !phone.replaceAll("[^0-9]", "").matches("[0-9]{7,10}"))
            throw new IllegalArgumentException("Enter a phone number with 7 to 10 digits.");
        return phone;
    }

    public static String barcode(String value) {
        if (value == null || value.trim().isEmpty()) throw new IllegalArgumentException("Enter a barcode.");
        return value.trim().toUpperCase(Locale.ROOT);
    }

    public static void limitText(TextField field, int max) {
        field.setTextFormatter(new TextFormatter<>(change -> {
            String value = change.getControlNewText();
            return value.codePointCount(0, value.length()) <= max ? change : null;
        }));
    }

    public static void restrict(TextField field, String pattern) {
        field.setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().matches(pattern) ? change : null));
    }

    public static void restrictPhone(TextField field) {
        field.setTextFormatter(new TextFormatter<>(change -> {
            String value = change.getControlNewText();
            return value.matches("\\+?[0-9 ()-]*") && value.replaceAll("[^0-9]", "").length() <= 10 ? change : null;
        }));
    }

    public static void restrictMoney(TextField field) {
        restrict(field, "[0-9]{0,10}(\\.[0-9]{0,2})?");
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
