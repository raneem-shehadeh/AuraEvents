package org.example.event.controller.manager;

import org.example.event.controller.shared.DashboardEventsModal;
import org.example.event.model.User;
import org.example.event.dao.DashboardDAO;
import org.example.event.dao.EventDAO;
import org.example.event.util.Navigation;
import org.example.event.controller.shared.FinanceTable;
import javafx.scene.control.Button;
import javafx.scene.Scene;

import java.util.function.BooleanSupplier;
import org.example.event.model.Event;
import org.example.event.util.FinancialData;
import org.example.event.controller.shared.StatusBadgeCell;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.beans.property.ReadOnlyStringWrapper;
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

    @FXML private Button viewAllEventsButton;

    private final DashboardDAO dao = new DashboardDAO();
    private List<Event> upcoming = List.of();
    private int request;

    @FXML
    private void initialize() {
        LocalDate today = EventDAO.today();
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

        bookingChart.setAnimated(false);
        financeChart.setAnimated(false);
        unavailable("Loading dashboard…");
    }

    void reload(Navigation navigation, Scene scene, BooleanSupplier active) {
        User actor = navigation.currentUser();
        showManager(actor);
        int token = ++request;
        unavailable("Loading dashboard…");
        navigation.manage(scene, () -> dao.loadManagerDashboard(actor), data -> {
            if (token != request || !active.getAsBoolean()) return;
            render(data);
        }, error -> {
            if (token == request && active.getAsBoolean()) unavailable(error);
        });
    }

    private void render(DashboardDAO.Manager data) {
        var today = data.today();
        dashboardDate.setText(HEADER_DATE.format(today));
        employeesCountLabel.setText(Long.toString(data.activeStaff()));
        pendingCount.setText(Long.toString(data.events().stream().filter(event -> event.status().equals("Planning")).count()));
        upcoming = data.events().stream().filter(event -> !event.date().isBefore(today) && !event.status().equals("Cancelled"))
                .sorted(Comparator.comparing(Event::date)).toList();
        upcomingCount.setText(Integer.toString(upcoming.size()));
        upcomingEvents.getItems().setAll(upcoming.stream().limit(PREVIEW_LIMIT).toList());
        FinanceTable.empty(upcomingEvents, "No upcoming events.");
        viewAllEventsButton.setDisable(false);
        YearMonth current = YearMonth.from(today);
        var counts = bookingCounts(data.events(), current);
        bookingTotal.setText(counts.stream().mapToLong(Long::longValue).sum() + " Bookings");
        setBookingCounts(counts);
        var monthly = FinancialData.persistedMonths(data.finance());
        List<FinancialData.Month> recent = new ArrayList<>();
        for (int offset = 2; offset >= 0; offset--) {
            YearMonth month = current.minusMonths(offset);
            recent.add(monthly.stream().filter(row -> row.month().equals(month)).findFirst()
                    .orElseGet(() -> new FinancialData.Month(month, FinancialData.persistedTotals(List.of()))));
        }
        FinanceController.setMonthly(financeChart, recent, MONTH);
    }

    private void unavailable(String message) {
        upcoming = List.of();
        for (Label label : List.of(employeesCountLabel, pendingCount, upcomingCount, bookingTotal)) label.setText("—");
        viewAllEventsButton.setDisable(true);
        upcomingEvents.getItems().clear();
        FinanceTable.empty(upcomingEvents, message);
        bookingChart.getData().clear();
        financeChart.getData().clear();
    }

    private void setBookingCounts(List<Long> counts) {
        bookingChart.getData().setAll(new PieChart.Data("Confirmed / Completed", counts.get(0)),
                new PieChart.Data("Cancelled", counts.get(1)), new PieChart.Data("Pending", counts.get(2)));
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
        table.getItems().setAll(upcoming);
        FinanceTable.empty(table, "No upcoming events.");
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
