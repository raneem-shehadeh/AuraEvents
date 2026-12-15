package org.example.event.controller.employee;

import org.example.event.controller.shared.DashboardEventsModal;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.StatusBadgeCell;

import javafx.scene.chart.BarChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import org.example.event.controller.shared.FinanceTable;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.dao.DashboardDAO;
import org.example.event.dao.EventDAO;
import org.example.event.dao.EventDAO.Row;
import javafx.util.StringConverter;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;

import java.util.List;


import org.example.event.controller.employee.EmployeeWorkspace.View;

public final class EmployeeDashboardController {
    private final DashboardDAO dao = new DashboardDAO();
    private final EventDAO events = new EventDAO();
    private EmployeeWorkspace workspace;
    private View view;
    private DashboardDAO.Employee snapshot;
    private int request;

    Runnable configure(EmployeeWorkspace workspace, View view) {
        this.workspace = workspace;
        this.view = view;
        return configure(view);
    }

    private Runnable configure(View view) {
        ComboBox<Row> picker = view.get("eventComboBox");
        picker.setConverter(new StringConverter<>() {
            @Override public String toString(Row row) { return row == null ? "" : row.event().name(); }
            @Override public Row fromString(String value) { return null; }
        });
        TableView<Row> upcomingTable = view.get("upcomingTable");
        configureUpcoming(upcomingTable);
        PieChart attendance = view.get("attendancePieChart");
        BarChart<String, Number> byType = view.get("salesByTypeChart");
        NumberAxis salesAxis = (NumberAxis) byType.getYAxis();
        salesAxis.setAutoRanging(false);
        Runnable updateAttendance = () -> {
            if (snapshot == null) {
                attendance.getData().clear();
                view.text("attendedCountLabel", "—");
                view.text("notYetCountLabel", "—");
                return;
            }
            var counts = picker.getValue() == null ? DashboardDAO.Attendance.EMPTY : counts(picker.getValue());
            view.text("attendedCountLabel", counts.attended());
            view.text("notYetCountLabel", counts.sold() - counts.attended());
            attendance.getData().setAll(new PieChart.Data("Attended", counts.attended()),
                    new PieChart.Data("Not Yet", counts.sold() - counts.attended()));
        };
        picker.valueProperty().addListener((observable, old, value) -> updateAttendance.run());
        view.button("viewAll").setOnAction(action -> viewAll());
        view.button("quickSell").setOnAction(action -> workspace.openSection("Sell Ticket"));
        view.button("quickScan").setOnAction(action -> workspace.openSection("Check-In"));
        return () -> {
            var actor = workspace.navigationContext.currentUser();
            view.text("welcomeLabel", "Welcome back, " + actor.fullName());
            view.text("dateLabel", EmployeeWorkspace.HEADER_DATE.format(EventDAO.today()));
            var selected = picker.getValue();
            upcomingTable.getItems().clear();
            snapshot = null;
            FinanceTable.empty(upcomingTable, "Loading dashboard…");
            view.button("viewAll").setDisable(true);
            picker.getItems().clear();
            picker.setValue(null);
            picker.setDisable(true);
            for (String id : List.of("todaysEventsLabel", "mySalesTodayLabel", "checkedInTodayLabel")) view.text(id, "—");
            updateAttendance.run();
            byType.getData().clear();
            int token = ++request;
            workspace.navigationContext.manage(workspace.scene, () -> dao.loadEmployeeDashboard(actor), loaded -> {
                if (token != request || !workspace.showing(view)) return;
                snapshot = loaded;
                view.text("dateLabel", EmployeeWorkspace.HEADER_DATE.format(loaded.today()));
                var today = loaded.eligible().stream().filter(row -> row.event().date().equals(loaded.today())).toList();
                view.text("todaysEventsLabel", today.size());
                view.text("mySalesTodayLabel", loaded.personalToday().count() + " · " + EmployeeWorkspace.money(loaded.personalToday().revenue()));
                view.text("checkedInTodayLabel", loaded.checkedInToday());
                upcomingTable.getItems().setAll(loaded.eligible().stream().limit(3).toList());
                FinanceTable.empty(upcomingTable, "No eligible upcoming events.");
                view.button("viewAll").setDisable(false);
                picker.getItems().setAll(today);
                picker.setDisable(today.isEmpty());
                picker.setValue(today.stream().filter(row -> selected != null && row.event().key().equals(selected.event().key()))
                        .findFirst().orElse(today.isEmpty() ? null : today.getFirst()));
                updateAttendance.run();
                XYChart.Series<String, Number> counts = new XYChart.Series<>();
                long maximum = 0;
                for (String type : EmployeeWorkspace.TYPES) {
                    long count = loaded.personalToday().types().getOrDefault(type, 0L);
                    counts.getData().add(new XYChart.Data<>(type, count));
                    maximum = Math.max(maximum, count);
                }
                salesAxis.setUpperBound(Math.max(4, maximum + 1));
                salesAxis.setTickUnit(Math.max(1, Math.ceil(salesAxis.getUpperBound() / 5)));
                byType.getData().setAll(List.of(counts));
            }, error -> {
                if (token == request && workspace.showing(view)) FinanceTable.empty(upcomingTable, error);
            });
        };
    }

    private DashboardDAO.Attendance counts(Row row) {
        return snapshot.attendance().getOrDefault(row.event().key(), DashboardDAO.Attendance.EMPTY);
    }

    private void configureUpcoming(TableView<Row> table) {
        EmployeeWorkspace.columns(table, List.of(row -> row.event().name(), row -> EventDialogs.DATE.format(row.event().date()),
                Row::venue, row -> Long.toString(counts(row).sold()), row -> row.event().status()));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        for (int index = 0; index < table.getColumns().size() - 1; index++) {
            @SuppressWarnings("unchecked")
            TableColumn<Row, String> column = (TableColumn<Row, String>) table.getColumns().get(index);
            column.setCellFactory(ignored -> new TableCell<>() {
                private final Tooltip fullText = new Tooltip();

                @Override
                protected void updateItem(String text, boolean empty) {
                    super.updateItem(text, empty);
                    setText(empty ? null : text);
                    fullText.setText(text);
                    setTooltip(empty || text == null || text.isBlank() ? null : fullText);
                }
            });
        }
        @SuppressWarnings("unchecked")
        TableColumn<Row, String> status = (TableColumn<Row, String>) table.getColumns().getLast();
        status.setCellFactory(ignored -> new StatusBadgeCell<>());
        FinanceTable.empty(table, "No eligible upcoming events.");
        table.setRowFactory(ignored -> {
            TableRow<Row> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    int id = row.getItem().event().key();
                    int token = request;
                    var actor = workspace.navigationContext.currentUser();
                    var owner = table.getScene().getWindow();
                    workspace.navigationContext.manage(workspace.scene, () -> events.findDetails(actor, id), details -> {
                        if (token == request && workspace.showing(view) && owner.isShowing()) EventDialogs.showDetails(owner, details, false);
                    }, error -> {
                        if (token == request && workspace.showing(view) && owner.isShowing()) {
                            ManagementDialogs.blocked(owner, "Event Details", error);
                        }
                    });
                }
            });
            return row;
        });
    }

    private void viewAll() {
        if (snapshot == null) return;
        TableView<Row> table = new TableView<>();
        for (String heading : List.of("Event", "Date", "Venue", "Tickets Sold", "Status")) {
            table.getColumns().add(new TableColumn<>(heading));
        }
        table.getStyleClass().add("events-table");
        configureUpcoming(table);
        double[] widths = {225, 110, 155, 105, 100};
        for (int index = 0; index < widths.length; index++) {
            table.getColumns().get(index).setPrefWidth(widths[index]);
        }
        table.getItems().setAll(snapshot.eligible());
        DashboardEventsModal.show(workspace.scene.getWindow(), "Today's / Upcoming Events", table, 750);
    }

}
