package org.example.event.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public record Event(String id, String name, LocalDate date, String status, String type,
             UUID clientKey, UUID employeeKey, String venue, BigDecimal budget, UUID key) {
    public Event(String id, String name, LocalDate date, String status, String type,
          UUID clientKey, UUID employeeKey, String venue, BigDecimal budget) {
        this(id, name, date, status, type, clientKey, employeeKey, venue, budget, UUID.randomUUID());
    }
    public static final List<String> TYPES = List.of("Community", "Corporate", "Private", "Wedding");
    public static final List<String> STATUSES = List.of("Confirmed", "Pending", "Cancelled");

    public static String nextId(List<Event> events) {
        int next = events.stream().mapToInt(event -> Integer.parseInt(event.id().substring(3))).max().orElse(0) + 1;
        return formatId(next);
    }

    public static String formatId(int number) {
        return String.format(Locale.ROOT, "EV-%03d", number);
    }
}
