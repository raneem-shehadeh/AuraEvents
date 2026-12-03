package org.example.event.controller.organizer;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.chart.PieChart;
import org.example.event.controller.shared.DashboardEventsModal;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.StatusBadgeCell;
import org.example.event.model.Event;
import org.example.event.util.ApplicationData;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.List;
import java.util.function.Function;

public final class OrganizerDashboardController {
    @FXML private Label greeting, dashboardDate, eventCount, upcomingCount, planningCount, clientCount,
            statusPlanning, statusConfirmed, statusCompleted, statusCancelled, chartCount,
            attentionName1, attentionName2, attentionDate1, attentionDate2, attentionNote1, attentionNote2;
    @FXML private PieChart statusChart;
    @FXML private Button viewAll, plan1, plan2, newEvent, addClient;
    @FXML private TableView<Event> upcomingTable;

    void configure(OrganizerWorkspace workspace, ApplicationData data, Integer organizer) {
        LocalDate today = LocalDate.now();
        List<Event> assigned = data.planning.assigned(organizer);
        List<Event> upcoming = assigned.stream().filter(event -> !event.date().isBefore(today)
                && !event.status().equals("Cancelled")).toList();
        var labels = List.of(statusConfirmed, statusCancelled, statusPlanning, statusCompleted);
        var statuses = List.of("Confirmed", "Cancelled", "Planning", "Completed");
        statusChart.getData().clear();
        for (int i = 0; i < statuses.size(); i++) {
            String status = statuses.get(i);
            long count = assigned.stream().filter(event -> status(event, today).equals(status)).count();
            labels.get(i).setText(Long.toString(count));
            statusChart.getData().add(new PieChart.Data(status, count));
        }
        greeting.setText("Welcome back, " + data.staff(organizer).fullName());
        greeting.setAccessibleText("Welcome back, " + data.staff(organizer).fullName());
        dashboardDate.setText(DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH).format(today));
        eventCount.setText(Integer.toString(assigned.size()));
        chartCount.setText(assigned.size() + " Events");
        upcomingCount.setText(Long.toString(upcoming.stream().filter(event -> !event.date().isAfter(today.plusDays(30))).count()));
        planningCount.setText(Long.toString(assigned.stream().filter(event -> "Planning".equals(event.status())).count()));
        clientCount.setText(Long.toString(assigned.stream().map(Event::clientKey).filter(key -> key != null).distinct().count()));
        bindTable(upcomingTable, data);
        upcomingTable.getItems().setAll(upcoming.stream().limit(4).toList());
        viewAll.setOnAction(action -> {
            TableView<Event> table = new TableView<>();
            upcomingTable.getColumns().forEach(column -> {
                TableColumn<Event, String> copy = new TableColumn<>(column.getText());
                copy.setPrefWidth(column.getPrefWidth());
                table.getColumns().add(copy);
            });
            table.getStyleClass().addAll("events-table", "organizer-upcoming");
            table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            bindTable(table, data);
            table.getItems().setAll(upcoming);
            DashboardEventsModal.show(viewAll.getScene().getWindow(), "Upcoming Events", table, 820);
        });
        var attention = upcoming.stream().filter(event -> !data.planning.hasBookings(event) && !event.status().equals("Completed")).limit(2).toList();
        configureAttention(workspace, data, attention.isEmpty() ? null : attention.getFirst(), attentionName1,
                attentionDate1, attentionNote1, plan1, "No events need attention");
        configureAttention(workspace, data, attention.size() < 2 ? null : attention.get(1), attentionName2,
                attentionDate2, attentionNote2, plan2, "");
        newEvent.setOnAction(action -> workspace.createEvent(false));
        addClient.setOnAction(action -> workspace.clients(true));
    }

    private static String status(Event event, LocalDate today) {
        return event.status();
    }

    private static void configureAttention(OrganizerWorkspace workspace, ApplicationData data, Event event,
                                           Label name, Label date, Label note, Button button, String empty) {
        name.setText(event == null ? empty : event.name());
        name.setTooltip(event == null ? null : new Tooltip(event.name()));
        date.setText(event == null ? "" : EventDialogs.DATE.format(event.date()));
        note.setText(event == null ? "" : !data.planning.hasBookings(event) ? "No vendor scheduled" : data.planning.progress(event));
        button.setVisible(event != null);
        button.setOnAction(action -> { if (event != null) workspace.planning(PlanningCategory.SPEAKER, event.key()); });
        if (event == null && empty.isBlank()) name.getParent().setVisible(false);
    }

    private static void bindTable(TableView<Event> table, ApplicationData data) {
        List<Function<Event, String>> values = List.of(Event::name, event -> EventDialogs.clientName(data.clients, event.clientKey()),
                data.planning::venueName, event -> EventDialogs.DATE.format(event.date()), event -> status(event, LocalDate.now()));
        for (int i = 0; i < values.size(); i++) {
            int index = i;
            @SuppressWarnings("unchecked")
            TableColumn<Event, String> column = (TableColumn<Event, String>) table.getColumns().get(i);
            column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(values.get(index).apply(cell.getValue())));
            if (index == 4) column.setCellFactory(ignored -> new StatusBadgeCell<>());
            else column.setCellFactory(ignored -> new TableCell<>() {
                @Override protected void updateItem(String item, boolean empty) {
                    super.updateItem(item, empty);
                    setText(empty ? null : item);
                    setTooltip(empty || item == null ? null : new Tooltip(item));
                }
            });
        }
        Label empty = new Label("No upcoming assigned events.");
        empty.getStyleClass().add("management-empty");
        table.setPlaceholder(empty);
    }
}
