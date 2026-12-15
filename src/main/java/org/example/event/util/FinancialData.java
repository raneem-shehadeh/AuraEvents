package org.example.event.util;

import org.example.event.model.FinanceSnapshot.Row;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.TreeMap;
import java.util.stream.Collectors;

public final class FinancialData {
    private FinancialData() {}

    public record Totals(BigDecimal revenue, BigDecimal expenses, BigDecimal profit, BigDecimal netRemaining, BigDecimal amountDue) {}
    public record Month(YearMonth month, Totals totals) {}

    public static boolean dateMatches(LocalDate day, LocalDate from, LocalDate to) {
        return (from == null || !day.isBefore(from)) && (to == null || !day.isAfter(to));
    }

    public static Totals persistedTotals(List<Row> rows) {
        BigDecimal revenue = rows.stream().map(Row::revenue).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal expenses = rows.stream().map(Row::expenses).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal profit = rows.stream().map(Row::profit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal remaining = rows.stream().map(Row::remaining).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal due = rows.stream().map(row -> row.remaining().max(BigDecimal.ZERO)).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Totals(revenue, expenses, profit, remaining, due);
    }

    public static List<Month> persistedMonths(List<Row> rows) {
        return rows.stream().collect(Collectors.groupingBy(row -> YearMonth.from(row.date()),
                        TreeMap::new, Collectors.toList())).entrySet().stream()
                .map(entry -> new Month(entry.getKey(), persistedTotals(entry.getValue()))).toList();
    }

}
