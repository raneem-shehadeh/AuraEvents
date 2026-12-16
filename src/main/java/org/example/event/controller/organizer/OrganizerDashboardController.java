package org.example.event.controller.organizer;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.fxml.FXML;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.chart.PieChart;
import org.example.event.controller.shared.DashboardEventsModal;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.FinanceTable;
import org.example.event.controller.shared.StatusBadgeCell;
import org.example.event.dao.DashboardDAO;
import org.example.event.dao.EventDAO;
import org.example.event.util.Navigation;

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
    @FXML private TableView<EventDAO.Row> upcomingTable;

    private final DashboardDAO dao = new DashboardDAO();
    private int request;

    void reload(OrganizerWorkspace workspace, Navigation navigation, Scene scene) {
        var actor = navigation.currentUser();
        greeting.setText("Welcome back, " + actor.fullName());
        greeting.setAccessibleText(greeting.getText());
        date(EventDAO.today());
        bindTable(upcomingTable);
        newEvent.setOnAction(action -> workspace.createEvent());
        addClient.setOnAction(action -> workspace.clients(true));
        unavailable("Loading dashboard…");
        int token = ++request;
        navigation.manage(scene, () -> dao.loadOrganizerDashboard(actor), data -> {
            if (token == request && upcomingTable.getScene() == scene) render(workspace, data);
        }, error -> {
            if (token == request && upcomingTable.getScene() == scene) unavailable(error);
        });
    }

    private void render(OrganizerWorkspace workspace, DashboardDAO.Organizer data) {
        var today = data.today();
        var assigned = data.owned();
        List<EventDAO.Row> upcoming = assigned.stream().filter(row -> !row.event().date().isBefore(today)
                && !row.event().status().equals("Cancelled")).toList();
        var labels = List.of(statusConfirmed, statusCancelled, statusPlanning, statusCompleted);
        var statuses = List.of("Confirmed", "Cancelled", "Planning", "Completed");
        statusChart.getData().clear();
        for (int i = 0; i < statuses.size(); i++) {
            String status = statuses.get(i);
            long count = assigned.stream().filter(row -> row.event().status().equals(status)).count();
            labels.get(i).setText(Long.toString(count));
            statusChart.getData().add(new PieChart.Data(status, count));
        }
        date(today);
        eventCount.setText(Integer.toString(assigned.size()));
        chartCount.setText(assigned.size() + " Events");
        upcomingCount.setText(Long.toString(upcoming.stream().filter(row -> !row.event().date().isAfter(today.plusDays(30))).count()));
        planningCount.setText(Long.toString(assigned.stream().filter(row -> "Planning".equals(row.event().status())).count()));
        clientCount.setText(Long.toString(assigned.stream().map(row -> row.event().clientKey()).distinct().count()));
        upcomingTable.getItems().setAll(upcoming.stream().limit(4).toList());
        FinanceTable.empty(upcomingTable, "No upcoming assigned events.");
        viewAll.setDisable(false);
        newEvent.setDisable(false);
        addClient.setDisable(false);
        viewAll.setOnAction(action -> {
            TableView<EventDAO.Row> table = new TableView<>();
            upcomingTable.getColumns().forEach(column -> {
                TableColumn<EventDAO.Row, String> copy = new TableColumn<>(column.getText());
                copy.setPrefWidth(column.getPrefWidth());
                table.getColumns().add(copy);
            });
            table.getStyleClass().addAll("events-table", "organizer-upcoming");
            table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
            bindTable(table);
            table.getItems().setAll(upcoming);
            FinanceTable.empty(table, "No upcoming assigned events.");
            DashboardEventsModal.show(viewAll.getScene().getWindow(), "Upcoming Events", table, 820);
        });
        var attention = upcoming.stream().filter(row -> !data.booked().contains(row.event().key())
                && !row.event().status().equals("Completed")).limit(2).toList();
        configureAttention(workspace, attention.isEmpty() ? null : attention.getFirst(), attentionName1,
                attentionDate1, attentionNote1, plan1, "No events need attention");
        configureAttention(workspace, attention.size() < 2 ? null : attention.get(1), attentionName2,
                attentionDate2, attentionNote2, plan2, "");
    }

    private void date(java.time.LocalDate today) {
        dashboardDate.setText(DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH).format(today));
    }

    private void unavailable(String message) {
        for (Label label : List.of(eventCount, upcomingCount, planningCount, clientCount, chartCount,
                statusPlanning, statusConfirmed, statusCompleted, statusCancelled)) label.setText("—");
        statusChart.getData().clear();
        upcomingTable.getItems().clear();
        FinanceTable.empty(upcomingTable, message);
        viewAll.setDisable(true);
        newEvent.setDisable(true);
        addClient.setDisable(true);
        configureAttention(null, null, attentionName1, attentionDate1, attentionNote1, plan1, "—");
        configureAttention(null, null, attentionName2, attentionDate2, attentionNote2, plan2, "");
    }

    private static void configureAttention(OrganizerWorkspace workspace, EventDAO.Row row, Label name,
                                           Label date, Label note, Button button, String empty) {
        var event = row == null ? null : row.event();
        name.setText(event == null ? empty : event.name());
        name.setTooltip(event == null ? null : new Tooltip(event.name()));
        date.setText(event == null ? "" : EventDialogs.DATE.format(event.date()));
        note.setText(event == null ? "" : "No vendor scheduled");
        button.setVisible(event != null);
        button.setOnAction(event == null ? null : action -> workspace.planning(PlanningCategory.SPEAKER, event.key()));
        name.getParent().setVisible(event != null || !empty.isBlank());
    }

    private static void bindTable(TableView<EventDAO.Row> table) {
        List<Function<EventDAO.Row, String>> values = List.of(row -> row.event().name(), EventDAO.Row::client,
                EventDAO.Row::venue, row -> EventDialogs.DATE.format(row.event().date()), row -> row.event().status());
        for (int i = 0; i < values.size(); i++) {
            int index = i;
            @SuppressWarnings("unchecked")
            TableColumn<EventDAO.Row, String> column = (TableColumn<EventDAO.Row, String>) table.getColumns().get(i);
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
    }
}
