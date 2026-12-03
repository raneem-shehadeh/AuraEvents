package org.example.event.util;

import org.example.event.model.EventFinancialSummary;
import org.example.event.model.Ticket;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class FinancialData {
    private FinancialData() {}

    public record Totals(BigDecimal revenue, BigDecimal expenses, BigDecimal profit, BigDecimal netRemaining, BigDecimal amountDue) {}
    public record Month(YearMonth month, Totals totals) {}

    public static List<EventFinancialSummary> summaries(ApplicationData data) {
        Map<Integer, BigDecimal> ticketRevenue = data.tickets.stream().collect(Collectors.toMap(
                Ticket::eventKey, Ticket::price, BigDecimal::add));
        return data.events.stream().map(event -> new EventFinancialSummary(event, data.eventCosts(event.key()),
                ticketRevenue.getOrDefault(event.key(), BigDecimal.ZERO))).toList();
    }

    public static boolean dateMatches(LocalDate day, LocalDate from, LocalDate to) {
        return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to));
    }

    public static BigDecimal sum(List<EventFinancialSummary> rows, Function<EventFinancialSummary, BigDecimal> value) {
        return rows.stream().map(value).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    public static Totals totals(List<EventFinancialSummary> rows) {
        BigDecimal revenue = sum(rows, EventFinancialSummary::revenue);
        BigDecimal expenses = sum(rows, row -> row.costs().expenses());
        return new Totals(revenue, expenses, revenue.subtract(expenses), sum(rows, EventFinancialSummary::remaining),
                sum(rows, row -> row.remaining().max(BigDecimal.ZERO)));
    }

    public static List<Month> months(List<EventFinancialSummary> rows) {
        return rows.stream().collect(Collectors.groupingBy(row -> YearMonth.from(row.event().date()),
                        TreeMap::new, Collectors.toList())).entrySet().stream()
                .map(entry -> new Month(entry.getKey(), totals(entry.getValue()))).toList();
    }
}
