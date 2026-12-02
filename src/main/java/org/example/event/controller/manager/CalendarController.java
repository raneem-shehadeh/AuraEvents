package org.example.event.controller.manager;

import org.example.event.util.Navigation;

import org.example.event.model.Client;
import org.example.event.model.Employee;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.model.Event;

import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.RowConstraints;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.StageStyle;
import javafx.util.StringConverter;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

public class CalendarController {
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM uuuu", Locale.ENGLISH);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM uuuu", Locale.ENGLISH);
    private static final List<String> TYPES = Event.TYPES;
    private static final List<String> STATUSES = Event.STATUSES;
    private static final String ALL_EVENTS = "All Events";
    private static final String ALL_TYPES = "All Types";
    private static final String ALL_STATUS = "All Status";

    @FXML private ComboBox<YearMonth> monthPicker;
    @FXML private ComboBox<String> eventFilter;
    @FXML private ComboBox<String> typeFilter;
    @FXML private ComboBox<String> statusFilter;
    @FXML private GridPane calendarGrid;

    private ObservableList<Event> events;
    private List<Client> clients;
    private List<Employee> employees;

    public void setEvents(ObservableList<Event> events, List<Client> clients, List<Employee> employees) {
        this.events = events;
        this.clients = clients;
        this.employees = employees;
        monthPicker.setConverter(new StringConverter<>() {
            @Override
            public String toString(YearMonth month) {
                return month == null ? "" : MONTH.format(month);
            }

            @Override
            public YearMonth fromString(String text) {
                return YearMonth.parse(text, MONTH);
            }
        });
        typeFilter.getItems().setAll(ALL_TYPES);
        typeFilter.getItems().addAll(TYPES);
        typeFilter.setValue(ALL_TYPES);
        statusFilter.getItems().setAll(ALL_STATUS);
        statusFilter.getItems().addAll(STATUSES);
        statusFilter.setValue(ALL_STATUS);
        refreshEventFilter();
        showMonth(YearMonth.now());

        monthPicker.valueProperty().addListener((observable, oldValue, value) -> renderMonth());
        for (var filter : List.of(eventFilter, typeFilter, statusFilter)) {
            filter.valueProperty().addListener((observable, oldValue, value) -> renderMonth());
        }
        events.addListener((ListChangeListener<Event>) change -> {
            refreshEventFilter();
            renderMonth();
        });
        renderMonth();
    }

    @FXML
    private void previousMonth() {
        showMonth(monthPicker.getValue().minusMonths(1));
    }

    @FXML
    private void nextMonth() {
        showMonth(monthPicker.getValue().plusMonths(1));
    }

    private void showMonth(YearMonth month) {
        if (!monthPicker.getItems().contains(month)) {
            monthPicker.getItems().setAll(IntStream.rangeClosed(-12, 12).mapToObj(month::plusMonths).toList());
        }
        monthPicker.setValue(month);
    }

    private void refreshEventFilter() {
        String selected = eventFilter.getValue();
        eventFilter.getItems().setAll(ALL_EVENTS);
        eventFilter.getItems().addAll(events.stream().map(Event::name).distinct().sorted().toList());
        eventFilter.setValue(eventFilter.getItems().contains(selected) ? selected : ALL_EVENTS);
    }

    private void renderMonth() {
        YearMonth month = monthPicker.getValue();
        if (month == null) {
            return;
        }
        LocalDate today = LocalDate.now();
        LocalDate first = month.atDay(1);
        LocalDate sunday = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.SUNDAY));
        int offset = first.getDayOfWeek().getValue() % 7;
        int weeks = (offset + month.lengthOfMonth() + 6) / 7;
        calendarGrid.getChildren().removeIf(node -> GridPane.getRowIndex(node) != null && GridPane.getRowIndex(node) > 0);
        calendarGrid.getRowConstraints().remove(1, calendarGrid.getRowConstraints().size());

        var visibleEvents = events.stream()
                .filter(event -> matches(eventFilter.getValue(), ALL_EVENTS, event.name()))
                .filter(event -> matches(typeFilter.getValue(), ALL_TYPES, event.type()))
                .filter(event -> matches(statusFilter.getValue(), ALL_STATUS, event.status()))
                .toList();
        for (int week = 0; week < weeks; week++) {
            calendarGrid.getRowConstraints().add(new RowConstraints(46, 75, Double.MAX_VALUE, Priority.ALWAYS, null, true));
            for (int weekday = 0; weekday < 7; weekday++) {
                LocalDate date = sunday.plusDays(week * 7L + weekday);
                VBox day = new VBox(2);
                day.getStyleClass().add("calendar-day");
                day.setAccessibleText(DATE.format(date));
                day.setUserData(date);
                Label number = new Label(Integer.toString(date.getDayOfMonth()));
                number.getStyleClass().add("calendar-day-number");
                if (!YearMonth.from(date).equals(month)) {
                    number.getStyleClass().add("calendar-adjacent-date");
                }
                if (date.equals(today)) {
                    day.getStyleClass().add("calendar-today");
                    number.setAccessibleText("Today, " + DATE.format(date));
                }
                day.getChildren().add(number);
                var onDate = visibleEvents.stream().filter(event -> event.date().equals(date)).toList();
                if (!onDate.isEmpty()) {
                    day.getChildren().add(eventButton(onDate.getFirst()));
                }
                if (onDate.size() > 1) {
                    Button more = new Button("+" + (onDate.size() - 1) + " more");
                    more.getStyleClass().add("calendar-more");
                    more.setOnAction(action -> showDayEvents(date, onDate));
                    day.getChildren().add(more);
                }
                calendarGrid.add(day, weekday, week + 1);
            }
        }
    }

    private static boolean matches(String selected, String all, String value) {
        return selected == null || selected.equals(all) || selected.equals(value);
    }

    private Button eventButton(Event event) {
        Button button = new Button(event.name());
        button.setMinWidth(0);
        button.setMaxWidth(Double.MAX_VALUE);
        button.getStyleClass().addAll("calendar-event", "calendar-" + event.status().toLowerCase(Locale.ROOT));
        button.setTooltip(new Tooltip(event.name() + " · " + event.status()));
        button.setUserData(event);
        button.setOnAction(action -> showEvent(event));
        return button;
    }

    private void showDayEvents(LocalDate date, List<Event> onDate) {
        Dialog<ButtonType> dialog = dialog(DATE.format(date), ButtonType.CLOSE);
        VBox items = new VBox(5);
        for (var event : onDate) {
            Button button = eventButton(event);
            button.setOnAction(action -> {
                dialog.close();
                showEvent(event);
            });
            items.getChildren().add(button);
        }
        ScrollPane list = new ScrollPane(items);
        list.setFitToWidth(true);
        list.setPrefViewportHeight(Math.min(240, onDate.size() * 30.0));
        dialog.getDialogPane().setContent(list);
        dialog.showAndWait();
    }

    private void showEvent(Event event) {
        EventDialogs.showDetails(calendarGrid.getScene().getWindow(), event, clients, employees);
    }

    @FXML
    private void addEvent() {
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        Dialog<Event> dialog = dialog("Add Event", save, ButtonType.CANCEL);
        GridPane form = fields();
        form.getStyleClass().add("client-edit-form");
        TextField name = new TextField();
        var month = monthPicker.getValue();
        DatePicker date = new DatePicker(month.equals(YearMonth.now()) ? LocalDate.now() : month.atDay(1));
        date.setEditable(false);
        date.setMaxWidth(Double.MAX_VALUE);
        ComboBox<String> type = new ComboBox<>();
        type.getItems().setAll(TYPES);
        type.setPromptText("Select a type");
        type.setMaxWidth(Double.MAX_VALUE);
        ComboBox<String> status = new ComboBox<>();
        status.getItems().setAll(STATUSES);
        status.setValue("Confirmed");
        status.setMaxWidth(Double.MAX_VALUE);
        Label error = new Label();
        error.getStyleClass().add("client-form-error");
        form.addRow(0, new Label("Event"), name);
        form.addRow(1, new Label("Date"), date);
        form.addRow(2, new Label("Type"), type);
        form.addRow(3, new Label("Status"), status);
        form.add(error, 0, 4, 2, 1);
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().lookupButton(save).addEventFilter(ActionEvent.ACTION, action -> {
            if (name.getText().isBlank() || date.getValue() == null || type.getValue() == null || status.getValue() == null) {
                error.setText("Enter an event name, date, type, and status.");
                action.consume();
            }
        });
        dialog.setResultConverter(button -> button == save
                ? new Event(Event.nextId(events), name.getText().strip(),
                        date.getValue(), status.getValue(), type.getValue(), null, null, "", null)
                : null);
        dialog.showAndWait().ifPresent(event -> {
            events.add(event);
            eventFilter.setValue(ALL_EVENTS);
            typeFilter.setValue(ALL_TYPES);
            statusFilter.setValue(ALL_STATUS);
            showMonth(YearMonth.from(event.date()));
        });
    }

    private <T> Dialog<T> dialog(String title, ButtonType primary, ButtonType... secondary) {
        Dialog<T> dialog = new Dialog<>();
        dialog.initOwner(calendarGrid.getScene().getWindow());
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.initStyle(StageStyle.TRANSPARENT);
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        var pane = dialog.getDialogPane();
        pane.getStyleClass().add("client-dialog");
        pane.getStylesheets().add(Navigation.resource("css/aura-events.css").toExternalForm());
        pane.setPrefWidth(420);
        pane.getButtonTypes().setAll(primary);
        pane.getButtonTypes().addAll(secondary);
        pane.lookupButton(primary).getStyleClass().add("client-dialog-primary");
        for (ButtonType button : secondary) {
            pane.lookupButton(button).getStyleClass().add("client-dialog-secondary");
        }
        dialog.setOnShown(action -> {
            pane.getScene().setFill(Color.TRANSPARENT);
            var owner = dialog.getOwner();
            dialog.setX(owner.getX() + (owner.getWidth() - dialog.getWidth()) / 2);
            dialog.setY(owner.getY() + (owner.getHeight() - dialog.getHeight()) / 2);
        });
        return dialog;
    }

    private static GridPane fields() {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("client-fields");
        grid.setHgap(12);
        grid.setVgap(6);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().setAll(new ColumnConstraints(82), values);
        return grid;
    }

}
