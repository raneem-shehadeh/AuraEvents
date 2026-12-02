package org.example.event.controller.employee;

import org.example.event.controller.shared.StatusBadgeCell;

import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import org.example.event.model.Ticket;

import org.example.event.controller.employee.EmployeeWorkspace.View;

public final class MySalesController {
    private EmployeeWorkspace workspace;

    Runnable configure(EmployeeWorkspace workspace, View view) {
        this.workspace = workspace;
        return configure(view);
    }

    private Runnable configure(View view) {
        TableView<Ticket> table = view.get("salesTable");
        workspace.columns(table, List.of(Ticket::barcode, workspace::eventName, Ticket::buyer, Ticket::type,
                ticket -> workspace.money(ticket.price()), Ticket::payment, ticket -> workspace.TIME.format(ticket.soldAt()),
                ticket -> ticket.checkedAt() == null ? "Not Yet" : "Checked In"));
        @SuppressWarnings("unchecked")
        TableColumn<Ticket, String> checkStatus = (TableColumn<Ticket, String>) table.getColumns().getLast();
        checkStatus.setCellFactory(ignored -> new StatusBadgeCell<>());
        table.setPlaceholder(new Label("No matching sales."));
        TextField search = view.get("salesSearch");
        ComboBox<String> event = view.get("salesFilter"), date = view.get("salesDateFilter");
        date.setValue("All dates");
        Runnable update = () -> {
            var sales = workspace.ownSales();
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            String chosenEvent = event.getValue();
            var matches = sales.stream().filter(ticket -> chosenEvent == null || chosenEvent.equals("All Events")
                    || chosenEvent.equals(workspace.eventName(ticket))).filter(ticket -> matchesDate(ticket, date.getValue()))
                    .filter(ticket -> List.of(ticket.barcode(), ticket.buyer(), workspace.eventName(ticket)).stream()
                            .anyMatch(text -> text.toLowerCase(Locale.ROOT).contains(query)))
                    .sorted(Comparator.comparing(Ticket::soldAt).reversed()).toList();
            table.getItems().setAll(matches);
            view.text("salesCountLabel", matches.size() + " tickets");
            view.text("totalTicketsSoldLabel", sales.size());
            view.text("totalSalesAmountLabel", workspace.money(sales.stream().map(Ticket::price).reduce(BigDecimal.ZERO, BigDecimal::add)));
            view.text("ticketsCheckedInLabel", sales.stream().filter(ticket -> ticket.checkedAt() != null).count());
        };
        search.textProperty().addListener((observable, old, value) -> update.run());
        event.valueProperty().addListener((observable, old, value) -> update.run());
        date.valueProperty().addListener((observable, old, value) -> update.run());
        return () -> {
            String previous = event.getValue();
            event.getItems().setAll("All Events");
            event.getItems().addAll(workspace.ownSales().stream().map(workspace::eventName).distinct().sorted().toList());
            event.setValue(event.getItems().contains(previous) ? previous : "All Events");
            update.run();
        };
    }

    private static boolean matchesDate(Ticket ticket, String range) {
        LocalDate sold = ticket.soldAt().toLocalDate(), today = LocalDate.now();
        return switch (range == null ? "" : range) {
            case "Today" -> sold.equals(today);
            case "Last 7 days" -> !sold.isBefore(today.minusDays(6)) && !sold.isAfter(today);
            case "This month" -> YearMonth.from(sold).equals(YearMonth.from(today));
            default -> true;
        };
    }

}
