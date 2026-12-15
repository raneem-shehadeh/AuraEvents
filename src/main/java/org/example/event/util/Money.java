package org.example.event.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalTime;
import java.util.Locale;

public final class Money {
    private Money() {}

    public static String format(BigDecimal value) {
        if (value == null) return "";
        NumberFormat format = NumberFormat.getNumberInstance(Locale.ENGLISH);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return (value.signum() < 0 ? "-" : "") + "₪" + format.format(value.abs());
    }

    public static BigDecimal suggestedDjCost(BigDecimal hourlyRate, LocalTime start, LocalTime end) {
        SchemaValidation.timeRange(start, end);
        return hourlyRate.multiply(BigDecimal.valueOf(Duration.between(start, end).toSeconds()))
                .divide(BigDecimal.valueOf(3600), 2, RoundingMode.HALF_UP);
    }
}
