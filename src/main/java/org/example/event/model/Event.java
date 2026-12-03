package org.example.event.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;

public record Event(Integer key, String name, LocalDate date, String status,
                    Integer clientKey, int venueId, Integer organizerId, BigDecimal budget,
                    BigDecimal agreedVenueCost, BigDecimal clientPaidAmount, LocalTime startTime, LocalTime endTime) {
    public String id() { return formatId(key); }

    public Event withVenue(Venue venue) {
        return new Event(key, name, date, status, clientKey, venue.venueId(), organizerId, budget,
                venueId == venue.venueId() ? agreedVenueCost : venue.rentalCost(), clientPaidAmount, startTime, endTime);
    }

    public Event withOrganizer(Integer organizer) {
        return new Event(key, name, date, status, clientKey, venueId, organizer, budget,
                agreedVenueCost, clientPaidAmount, startTime, endTime);
    }

    public Event withClientPaidAmount(BigDecimal paid) {
        return new Event(key, name, date, status, clientKey, venueId, organizerId,
                budget, agreedVenueCost, paid, startTime, endTime);
    }

    public String paymentStatus() {
        if (clientPaidAmount.compareTo(budget) >= 0) return "Paid";
        return clientPaidAmount.signum() == 0 ? "Unpaid" : "Partial";
    }

    public static final List<String> STATUSES = List.of("Planning", "Confirmed", "Completed", "Cancelled");

    public static String formatId(int number) {
        return String.format(Locale.ROOT, "EV-%03d", number);
    }
}

