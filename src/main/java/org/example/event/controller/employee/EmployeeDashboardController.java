package org.example.event.controller.employee;

import org.example.event.controller.shared.DashboardEventsModal;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.StatusBadgeCell;

import javafx.scene.chart.BarChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.List;

import org.example.event.model.Ticket;
import org.example.event.model.Event;

import org.example.event.controller.employee.EmployeeWorkspace.View;

public final class EmployeeDashboardController {
    private EmployeeWorkspace workspace;

    Runnable configure(EmployeeWorkspace workspace, View view) {
        this.workspace = workspace;
        return configure(view);
    }

    private Runnable configure(View view) {
        ComboBox<Event> picker = view.get("eventComboBox");
        workspace.eventNames(picker);
        TableView<Event> upcomingTable = view.get("upcomingTable");
        configureUpcoming(upcomingTable);
        PieChart attendance = view.get("attendancePieChart");
        BarChart<String, Number> byType = view.get("salesByTypeChart");
        NumberAxis salesAxis = (NumberAxis) byType.getYAxis();
        salesAxis.setAutoRanging(false);
        Runnable updateAttendance = () -> {
            var tickets = workspace.eventTickets(picker.getValue());
            long arrived = tickets.stream().filter(ticket -> ticket.checkedAt() != null).count();
            view.text("attendedCountLabel", arrived);
            view.text("notYetCountLabel", tickets.size() - arrived);
            attendance.getData().setAll(new PieChart.Data("Attended", arrived),
                    new PieChart.Data("Not Yet", tickets.size() - arrived));
        };
        picker.valueProperty().addListener((observable, old, value) -> updateAttendance.run());
        view.button("viewAll").setOnAction(action -> viewAll());
        view.button("quickSell").setOnAction(action -> workspace.openSection("Sell Ticket"));
        view.button("quickScan").setOnAction(action -> workspace.openSection("Check-In"));
        return () -> {
            LocalDate today = LocalDate.now();
            var todaysEvents = workspace.upcoming().stream().filter(event -> event.date().equals(today)).toList();
            var todaySales = workspace.ownSales().stream().filter(ticket -> ticket.soldAt().toLocalDate().equals(today)).toList();
            view.text("welcomeLabel", "Welcome back, " + workspace.data.staff(workspace.employeeKey).fullName());
            view.text("dateLabel", workspace.HEADER_DATE.format(today));
            view.text("todaysEventsLabel", todaysEvents.size());
            var todayRevenue = todaySales.stream().map(Ticket::price).reduce(BigDecimal.ZERO, BigDecimal::add);
            view.text("mySalesTodayLabel", todaySales.size() + " · " + workspace.money(todayRevenue));
            view.text("checkedInTodayLabel", workspace.data.tickets.stream().filter(ticket -> ticket.checkedAt() != null
                    && ticket.checkedAt().toLocalDate().equals(today)).count());
            upcomingTable.getItems().setAll(workspace.upcoming().stream().limit(3).toList());
            workspace.selectEvents(picker, todaysEvents);
            updateAttendance.run();
            XYChart.Series<String, Number> counts = new XYChart.Series<>();
            long maximum = 0;
            for (String type : workspace.TYPES) {
                long count = todaySales.stream().filter(ticket -> ticket.type().equals(type)).count();
                counts.getData().add(new XYChart.Data<>(type, count));
                maximum = Math.max(maximum, count);
            }
            salesAxis.setUpperBound(Math.max(4, maximum + 1));
            salesAxis.setTickUnit(Math.max(1, Math.ceil(salesAxis.getUpperBound() / 5)));
            byType.getData().clear();
            byType.getData().add(counts);
        };
    }

    private void configureUpcoming(TableView<Event> table) {
        workspace.columns(table, List.of(Event::name, event -> EventDialogs.DATE.format(event.date()), workspace.data.planning::venueName,
                event -> Integer.toString(workspace.eventTickets(event).size()), Event::status));
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        for (int index = 0; index < table.getColumns().size() - 1; index++) {
            @SuppressWarnings("unchecked")
            TableColumn<Event, String> column = (TableColumn<Event, String>) table.getColumns().get(index);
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
        TableColumn<Event, String> status = (TableColumn<Event, String>) table.getColumns().getLast();
        status.setCellFactory(ignored -> new StatusBadgeCell<>());
        table.setPlaceholder(new Label("No eligible upcoming events."));
        table.setRowFactory(ignored -> {
            TableRow<Event> row = new TableRow<>();
            row.setOnMouseClicked(event -> {
                if (event.getClickCount() == 2 && !row.isEmpty()) {
                    EventDialogs.showDetails(workspace.scene.getWindow(), row.getItem(), workspace.data.clients, workspace.data.employees, workspace.data.planning, false);
                }
            });
            return row;
        });
    }

    private void viewAll() {
        TableView<Event> table = new TableView<>();
        for (String heading : List.of("Event", "Date", "Venue", "Tickets Sold", "Status")) {
            table.getColumns().add(new TableColumn<>(heading));
        }
        table.getStyleClass().add("events-table");
        configureUpcoming(table);
        double[] widths = {225, 110, 155, 105, 100};
        for (int index = 0; index < widths.length; index++) {
            table.getColumns().get(index).setPrefWidth(widths[index]);
        }
        table.getItems().setAll(workspace.upcoming());
        DashboardEventsModal.show(workspace.scene.getWindow(), "Today's / Upcoming Events", table, 750);
    }

}
