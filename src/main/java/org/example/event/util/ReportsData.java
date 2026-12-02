package org.example.event.util;

import org.example.event.model.Client;
import org.example.event.model.Employee;
import org.example.event.model.Event;
import org.example.event.model.EventFinancialSummary;
import org.example.event.model.Ticket;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;

public final class ReportsData {
    private ReportsData() {}

    public enum Type {
        FINANCIAL("Event Financial Report", "Event Title", "Event Date", "Budget", "Paid Amount",
                "Remaining Balance", "Total Expenses", "Ticket Revenue", "Net Profit", "Payment Status"),
        TICKETS("Ticket Sales Report", "Event Title", "Ticket Type", "Tickets Sold", "Total Revenue", "Attended"),
        EMPLOYEES("Employee Sales Performance", "Employee Name", "Tickets Sold", "Total Revenue"),
        VENUES("Venue Utilization", "Venue Name", "Total Bookings", "Total Venue Income"),
        CLIENTS("Client Outstanding Balances", "Client Name", "Total Events", "Total Budget", "Total Paid",
                "Outstanding Balance"),
        ABOVE_AVERAGE("Above-Average Profit Events", "Event Title", "Net Profit");

        private final String title;
        private final List<String> columns;

        Type(String title, String... columns) {
            this.title = title;
            this.columns = List.of(columns);
        }

        public List<String> columns() { return columns; }
        public boolean allowsEvent() { return this == FINANCIAL || this == TICKETS || this == EMPLOYEES; }
        public boolean usesSaleDate() { return this == TICKETS || this == EMPLOYEES; }
        @Override public String toString() { return title; }
    }

    public record EventChoice(UUID key, String title) {
        @Override public String toString() { return title; }
    }

    public static List<EventChoice> eventChoices(ApplicationData data, Type type) {
        var names = data.events.stream().collect(Collectors.toMap(Event::key, Event::name));
        if (type.usesSaleDate()) {
            data.tickets.forEach(ticket -> names.putIfAbsent(ticket.eventKey(), ticket.eventName()));
        }
        return names.entrySet().stream().map(entry -> new EventChoice(entry.getKey(), entry.getValue()))
                .sorted(Comparator.comparing(EventChoice::title).thenComparing(EventChoice::key)).toList();
    }

    public static List<List<Object>> generate(ApplicationData data, Type type, LocalDate from, LocalDate to, UUID eventKey) {
        if (type.usesSaleDate()) {
            var tickets = data.tickets.stream()
                    .filter(ticket -> eventKey == null || eventKey.equals(ticket.eventKey()))
                    .filter(ticket -> FinancialData.dateMatches(ticket.soldAt().toLocalDate(), from, to)).toList();
            return type == Type.TICKETS ? ticketRows(data, tickets) : employeeRows(data, tickets);
        }

        var events = FinancialData.summaries(data).stream()
                .filter(row -> eventKey == null || eventKey.equals(row.event().key()))
                .filter(row -> FinancialData.dateMatches(row.event().date(), from, to))
                .sorted(Comparator.comparing((EventFinancialSummary row) -> row.event().date())
                        .thenComparing(row -> row.event().name())).toList();
        return switch (type) {
            case FINANCIAL -> events.stream().map(row -> row(row.event().name(), row.event().date(), row.budget(),
                    row.costs().clientPaid(), row.remaining(), row.costs().expenses(), row.ticketRevenue(),
                    row.profit(), row.paymentStatus())).toList();
            case VENUES -> venueRows(data, events);
            case CLIENTS -> clientRows(data, events);
            case ABOVE_AVERAGE -> aboveAverage(events);
            default -> throw new IllegalArgumentException("Unsupported report: " + type);
        };
    }

    private record TicketGroup(UUID eventKey, String type) {}

    private static List<List<Object>> ticketRows(ApplicationData data, List<Ticket> tickets) {
        var names = data.events.stream().collect(Collectors.toMap(Event::key, Event::name));
        var groups = tickets.stream().collect(Collectors.groupingBy(ticket -> new TicketGroup(ticket.eventKey(), ticket.type())));
        return groups.entrySet().stream().map(entry -> {
            var sales = entry.getValue();
            var key = entry.getKey();
            return row(names.getOrDefault(key.eventKey(), sales.getFirst().eventName()), key.type(), sales.size(),
                    revenue(sales), sales.stream().filter(ticket -> ticket.checkedAt() != null).count());
        }).sorted(Comparator.comparing((List<Object> row) -> (String) row.get(0))
                .thenComparing(row -> (String) row.get(1))).toList();
    }

    private static List<List<Object>> employeeRows(ApplicationData data, List<Ticket> tickets) {
        Map<UUID, String> employees = data.employees.stream().collect(Collectors.toMap(Employee::key, Employee::fullName));
        return tickets.stream().collect(Collectors.groupingBy(Ticket::seller)).entrySet().stream()
                .map(entry -> row(employees.getOrDefault(entry.getKey(), "Former employee"),
                        entry.getValue().size(), revenue(entry.getValue())))
                .sorted(Comparator.comparing((List<Object> row) -> (BigDecimal) row.get(2)).reversed()
                        .thenComparing(row -> (String) row.get(0))).toList();
    }

    private static List<List<Object>> venueRows(ApplicationData data, List<EventFinancialSummary> events) {
        var venues = new TreeSet<>(data.venueCatalog());
        data.events.stream().map(Event::venue).filter(venue -> !venue.isBlank()).forEach(venues::add);
        var bookings = events.stream().filter(row -> !row.event().status().equals("Cancelled"))
                .collect(Collectors.groupingBy(row -> row.event().venue()));
        return venues.stream().map(venue -> {
            var rows = bookings.getOrDefault(venue, List.of());
            return row(venue, rows.size(), FinancialData.sum(rows, row -> row.costs().venue()));
        }).toList();
    }

    private static List<List<Object>> clientRows(ApplicationData data, List<EventFinancialSummary> events) {
        var byClient = events.stream().filter(row -> row.event().clientKey() != null)
                .collect(Collectors.groupingBy(row -> row.event().clientKey()));
        List<List<Object>> result = new ArrayList<>();
        for (Client client : data.clients.stream().sorted(Comparator.comparing(Client::name)).toList()) {
            var rows = byClient.getOrDefault(client.key(), List.of());
            BigDecimal outstanding = FinancialData.sum(rows, EventFinancialSummary::remaining);
            if (outstanding.signum() > 0) {
                result.add(row(client.name(), rows.size(), FinancialData.sum(rows, EventFinancialSummary::budget),
                        FinancialData.sum(rows, row -> row.costs().clientPaid()), outstanding));
            }
        }
        return result;
    }

    private static List<List<Object>> aboveAverage(List<EventFinancialSummary> events) {
        BigDecimal total = FinancialData.sum(events, EventFinancialSummary::profit);
        BigDecimal count = BigDecimal.valueOf(events.size());
        return events.stream().filter(row -> row.profit().multiply(count).compareTo(total) > 0)
                .sorted(Comparator.comparing(EventFinancialSummary::profit).reversed().thenComparing(row -> row.event().name()))
                .map(row -> row(row.event().name(), row.profit())).toList();
    }

    private static BigDecimal revenue(List<Ticket> sales) {
        return sales.stream().map(Ticket::price).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static List<Object> row(Object... values) {
        return List.of(values);
    }
}
