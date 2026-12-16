package org.example.event.controller.employee;

import org.example.event.controller.employee.EmployeeWorkspace.View;
import org.example.event.controller.shared.StatusBadgeCell;
import org.example.event.dao.TicketDAO;
import org.example.event.model.Ticket;

import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.AnchorPane;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class MySalesController {
    private final TicketDAO dao = new TicketDAO();
    private int request;
    private boolean loadingTicket;
    private TicketDAO.SalesSnapshot snapshot;
    private record EventChoice(Integer key, String title) {
        @Override public String toString() { return title; }
    }

    Runnable configure(EmployeeWorkspace workspace, View view) {
        TableView<TicketDAO.SaleRow> table = view.get("salesTable");
        workspace.columns(table, List.of(row -> row.ticket().barcode(), TicketDAO.SaleRow::event,
                row -> row.ticket().buyer(), row -> row.ticket().type(), row -> EmployeeWorkspace.money(row.ticket().price()),
                row -> row.ticket().payment(), row -> EmployeeWorkspace.TIME.format(row.ticket().soldAt()),
                row -> row.ticket().isAttended() ? "Checked In" : "Not Yet"));
        @SuppressWarnings("unchecked")
        TableColumn<TicketDAO.SaleRow, String> checkStatus = (TableColumn<TicketDAO.SaleRow, String>) table.getColumns().getLast();
        checkStatus.setCellFactory(ignored -> new StatusBadgeCell<>());
        var placeholder = new Label("No matching sales.");
        table.setPlaceholder(placeholder);
        var viewTicket = view.button("viewSoldTicket");
        var feedback = view.<Label>get("salesTicketFeedback");
        feedback.visibleProperty().bind(feedback.textProperty().isNotEmpty());
        feedback.visibleProperty().addListener((observable, previous, visible) ->
                AnchorPane.setTopAnchor(table, visible ? 332.0 : 304.0));
        var selection = table.getSelectionModel().selectedItemProperty();
        viewTicket.setDisable(true);
        selection.addListener((observable, old, selected) -> viewTicket.setDisable(loadingTicket || selected == null));
        viewTicket.setOnAction(action -> {
            var selected = selection.get();
            if (selected == null || viewTicket.isDisabled()) return;
            loadingTicket = true;
            viewTicket.setDisable(true);
            feedback.setText("");
            viewTicket.setText("Loading ticket…");
            var navigation = workspace.navigationContext;
            var actor = navigation.currentUser();
            navigation.manage(workspace.scene, () -> new org.example.event.util.ElectronicTickets()
                    .generate(actor, selected.ticket().ticketId()), document -> {
                loadingTicket = false;
                viewTicket.setDisable(selection.get() == null);
                viewTicket.setText("View Ticket");
                feedback.setText("");
                if (workspace.showing(view)) TicketDocuments.show(workspace.scene.getWindow(), document);
            }, error -> {
                loadingTicket = false;
                viewTicket.setDisable(selection.get() == null);
                viewTicket.setText("View Ticket");
                feedback.setText(error);
            });
        });
        TextField search = view.get("salesSearch");
        ComboBox<EventChoice> event = view.get("salesFilter");
        ComboBox<String> date = view.get("salesDateFilter");
        EventChoice allEvents = new EventChoice(null, "All Events");
        event.getItems().setAll(allEvents);
        event.setValue(allEvents);
        date.setValue("All dates");
        Runnable update = () -> {
            if (snapshot == null) {
                table.getItems().clear();
                for (String id : List.of("salesCountLabel", "totalTicketsSoldLabel", "totalSalesAmountLabel", "ticketsCheckedInLabel")) {
                    view.text(id, "—");
                }
                return;
            }
            String query = search.getText().strip().toLowerCase(Locale.ROOT);
            EventChoice chosen = event.getValue();
            var matches = snapshot.rows().stream()
                    .filter(row -> chosen == null || chosen.key() == null || chosen.key().equals(row.ticket().eventKey()))
                    .filter(row -> matchesDate(row.ticket(), date.getValue(), snapshot.today()))
                    .filter(row -> List.of(row.ticket().barcode(), row.ticket().buyer(), row.event()).stream()
                            .anyMatch(text -> text.toLowerCase(Locale.ROOT).contains(query)))
                    .toList();
            table.getItems().setAll(matches);
            var summary = snapshot.summary();
            view.text("salesCountLabel", matches.size() + " matching tickets");
            view.text("totalTicketsSoldLabel", summary.tickets());
            view.text("totalSalesAmountLabel", EmployeeWorkspace.money(summary.amount()));
            view.text("ticketsCheckedInLabel", summary.attended());
        };
        search.textProperty().addListener((observable, old, value) -> update.run());
        event.valueProperty().addListener((observable, old, value) -> update.run());
        date.valueProperty().addListener((observable, old, value) -> update.run());
        return () -> {
            int token = ++request;
            var navigation = workspace.navigationContext;
            var actor = navigation.currentUser();
            placeholder.setText("Loading sales…");
            navigation.manage(workspace.scene, () -> dao.salesSnapshot(actor), loaded -> {
                if (token != request) return;
                EventChoice previous = event.getValue();
                snapshot = loaded;
                placeholder.setText("No matching sales.");
                event.getItems().setAll(allEvents);
                event.getItems().addAll(loaded.rows().stream().map(row -> new EventChoice(row.ticket().eventKey(), row.event()))
                        .distinct().sorted(Comparator.comparing(EventChoice::title)).toList());
                event.setValue(event.getItems().contains(previous) ? previous : allEvents);
                update.run();
            }, error -> {
                if (token != request) return;
                snapshot = null;
                event.getItems().setAll(allEvents);
                event.setValue(allEvents);
                placeholder.setText(error);
                update.run();
            });
        };
    }

    private static boolean matchesDate(Ticket ticket, String range, LocalDate today) {
        LocalDate sold = ticket.soldAt().toLocalDate();
        return switch (range == null ? "" : range) {
            case "Today" -> sold.equals(today);
            case "Last 7 days" -> !sold.isBefore(today.minusDays(6)) && !sold.isAfter(today);
            case "This month" -> YearMonth.from(sold).equals(YearMonth.from(today));
            default -> true;
        };
    }
}
