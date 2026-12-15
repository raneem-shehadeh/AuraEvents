package org.example.event.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;

public record Event(Integer key, String name, LocalDate date, String status,
                    Integer clientKey, int venueId, Integer organizerId, BigDecimal budget,
                    BigDecimal agreedVenueCost, BigDecimal clientPaidAmount, LocalTime startTime, LocalTime endTime) {
    public Event {
        name = org.example.event.util.SchemaValidation.required(name, "Event title");
        org.example.event.util.SchemaValidation.money(budget);
        org.example.event.util.SchemaValidation.money(agreedVenueCost);
        org.example.event.util.SchemaValidation.money(clientPaidAmount);
        if (clientPaidAmount.compareTo(budget) > 0)
            throw new IllegalArgumentException("Budget cannot be below the amount already paid ("
                    + org.example.event.util.Money.format(clientPaidAmount) + ").");
    }

    public boolean isPlanning() { return "Planning".equals(status); }

    public boolean acceptsPayment() {
        return "Confirmed".equals(status) || "Completed".equals(status);
    }

    public String id() { return formatId(key); }

    public Event withOrganizer(Integer organizer) {
        return new Event(key, name, date, status, clientKey, venueId, organizer, budget,
                agreedVenueCost, clientPaidAmount, startTime, endTime);
    }

    public String paymentStatus() {
        if (clientPaidAmount.signum() == 0) return "Unpaid";
        return clientPaidAmount.compareTo(budget) < 0 ? "Partial" : "Paid";
    }

    public static List<String> allowedStatuses(String previous) {
        if (previous == null) return List.of("Planning");
        return switch (previous) {
            case "Planning" -> List.of("Planning", "Confirmed", "Cancelled");
            case "Confirmed" -> List.of("Confirmed", "Completed", "Cancelled");
            case "Completed", "Cancelled" -> List.of(previous);
            default -> List.of();
        };
    }

    public static final List<String> STATUSES = List.of("Planning", "Confirmed", "Completed", "Cancelled");

    public static String formatId(int number) {
        return String.format(Locale.ROOT, "EV-%03d", number);
    }
}

