package org.example.event.controller.manager;

import org.example.event.controller.shared.DashboardEventsModal;
import org.example.event.model.User;
import org.example.event.model.Event;
import org.example.event.util.FinancialData;
import org.example.event.util.ApplicationData;
import org.example.event.controller.shared.StatusBadgeCell;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.PieChart;
import java.time.YearMonth;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class ManagerDashboardController {
    private static final int PREVIEW_LIMIT = 3;
    private static final DateTimeFormatter HEADER_DATE = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH);
    private static final DateTimeFormatter EVENT_DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM", Locale.ENGLISH);

    @FXML private Label welcomeLabel;
    @FXML private Label dashboardDate;
    @FXML private Label employeesCountLabel;
    @FXML private Label upcomingCount;
    @FXML private Label pendingCount;
    @FXML private Label bookingTotal;
    @FXML private TableView<Event> upcomingEvents;
    @FXML private TableColumn<Event, String> eventName;
    @FXML private TableColumn<Event, LocalDate> eventDate;
    @FXML private TableColumn<Event, String> eventStatus;
    @FXML private PieChart bookingChart;
    @FXML private BarChart<String, Number> financeChart;

    private ObservableList<Event> events;

    @FXML
    private void initialize() {
        LocalDate today = LocalDate.now();
        dashboardDate.setText(HEADER_DATE.format(today));

        eventName.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().name()));
        eventDate.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(cell.getValue().date()));
        eventDate.setCellFactory(column -> new TableCell<>() {
            @Override
            protected void updateItem(LocalDate date, boolean empty) {
                super.updateItem(date, empty);
                setText(empty || date == null ? null : EVENT_DATE.format(date));
            }
        });
        eventStatus.setCellValueFactory(cell -> new ReadOnlyStringWrapper(cell.getValue().status()));
        eventStatus.setCellFactory(column -> new StatusBadgeCell<>());
        upcomingEvents.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);

        for (String status : List.of("Confirmed / Completed", "Cancelled", "Pending")) {
            bookingChart.getData().add(new PieChart.Data(status, 0));
        }
        financeChart.setAnimated(false);
    }

    void refreshFinances(ApplicationData data) {
        var monthly = FinancialData.months(FinancialData.summaries(data));
        YearMonth current = YearMonth.now();
        List<FinancialData.Month> recent = new ArrayList<>();
        for (int offset = 2; offset >= 0; offset--) {
            YearMonth month = current.minusMonths(offset);
            recent.add(monthly.stream().filter(row -> row.month().equals(month)).findFirst()
                    .orElseGet(() -> new FinancialData.Month(month, FinancialData.totals(List.of()))));
        }
        FinanceController.setMonthly(financeChart, recent, MONTH);
    }

    public void setEvents(ObservableList<Event> events) {
        this.events = events;
        refreshEventSummary();
        events.addListener((ListChangeListener<Event>) change -> refreshEventSummary());
    }

    public void showEmployeeCount(int count) {
        employeesCountLabel.setText(Integer.toString(count));
    }

    private List<Event> upcoming() {
        LocalDate today = LocalDate.now();
        return events.stream().filter(event -> !event.date().isBefore(today) && !event.status().equals("Cancelled"))
                .sorted(Comparator.comparing(Event::date)).toList();
    }

    private void refreshEventSummary() {
        var upcoming = upcoming();
        List<Long> counts = bookingCounts(events, YearMonth.now());
        bookingTotal.setText(counts.stream().mapToLong(Long::longValue).sum() + " Bookings");
        for (int i = 0; i < counts.size(); i++) {
            bookingChart.getData().get(i).setPieValue(counts.get(i));
        }
        pendingCount.setText(Long.toString(events.stream().filter(event -> event.status().equals("Planning")).count()));
        upcomingCount.setText(Integer.toString(upcoming.size()));
        upcomingEvents.getItems().setAll(upcoming.stream().limit(PREVIEW_LIMIT).toList());
    }

    static List<Long> bookingCounts(List<Event> events, YearMonth month) {
        var current = events.stream().filter(event -> YearMonth.from(event.date()).equals(month)).toList();
        return List.of(
                current.stream().filter(event -> "Confirmed".equals(event.status()) || "Completed".equals(event.status())).count(),
                current.stream().filter(event -> "Cancelled".equals(event.status())).count(),
                current.stream().filter(event -> "Planning".equals(event.status())).count());
    }

    public void showManager(User manager) {
        String firstName = manager.fullName().split("\\s+", 2)[0];
        welcomeLabel.setText("Welcome back, " + firstName);
        welcomeLabel.setAccessibleText("Welcome back, " + manager.fullName());
    }

    @FXML
    private void viewAllEvents() {
        TableView<Event> table = new TableView<>();
        table.getStyleClass().add("events-table");
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
        table.getColumns().add(copyEventColumn(eventName, 275));
        table.getColumns().add(copyEventColumn(eventDate, 145));
        table.getColumns().add(copyEventColumn(eventStatus, 160));
        table.getItems().setAll(upcoming());
        DashboardEventsModal.show(upcomingEvents.getScene().getWindow(), "Upcoming Events", table, 650);
    }

    private <T> TableColumn<Event, T> copyEventColumn(
            TableColumn<Event, T> source, double width) {
        TableColumn<Event, T> column = new TableColumn<>(source.getText());
        column.setPrefWidth(width);
        column.setCellValueFactory(source.getCellValueFactory());
        column.setCellFactory(source.getCellFactory());
        return column;
    }

}
