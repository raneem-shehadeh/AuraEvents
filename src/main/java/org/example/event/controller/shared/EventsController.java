package org.example.event.controller.shared;

import org.example.event.model.Client;
import org.example.event.model.Employee;
import org.example.event.model.Event;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

public class EventsController {
    private static final String ALL_STATUS = "All Status";
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM uuuu", Locale.ENGLISH);

    @FXML private TextField eventSearch;
    @FXML private ComboBox<String> eventStatusFilter;
    @FXML private ComboBox<YearMonth> eventMonthFilter;
    @FXML private TableView<Event> eventTable;
    @FXML private TableColumn<Event, String> eventIdColumn, eventNameColumn, eventClientColumn,
            eventTimeColumn, eventVenueColumn, eventStatusColumn;
    @FXML private TableColumn<Event, LocalDate> eventDateColumn;
    @FXML private TableColumn<Event, BigDecimal> eventBudgetColumn;
    @FXML private TableColumn<Event, Event> eventActionsColumn;
    @FXML private Label totalEvents, upcomingEvents, completedEvents, pendingEvents;

    private ObservableList<Event> events;
    private List<Client> clients;
    private List<Employee> employees;
    private boolean readOnly;
    private java.util.function.Consumer<Event> planEvent;
    private Runnable createEvent;
    private org.example.event.util.EventPlanning planning;
    private List<org.example.event.model.Venue> venues = List.of();

    public void setOrganizerActions(Runnable createEvent, java.util.function.Consumer<Event> planEvent) {
        readOnly = true;
        this.createEvent = createEvent;
        this.planEvent = planEvent;
    }

    public void setManagerPlanning(org.example.event.util.EventPlanning planning, List<org.example.event.model.Venue> venues) {
        this.venues = venues;
        setManagerPlanning(planning);
    }

    public void setManagerPlanning(org.example.event.util.EventPlanning planning) {
        this.planning = planning;
    }

    public void setReadOnlyEvents(ObservableList<Event> events, ObservableList<Client> clients,
                           Employee employee) {
        readOnly = true;
        setEvents(events, clients, List.of(employee));
    }

    public void setEvents(ObservableList<Event> events, ObservableList<Client> clients, List<Employee> employees) {
        this.events = events;
        this.clients = clients;
        this.employees = employees;
        bind(eventIdColumn, Event::id);
        bind(eventNameColumn, Event::name);
        bind(eventClientColumn, event -> EventDialogs.clientName(clients, event.clientKey()));
        bind(eventTimeColumn, event -> event.startTime() + " – " + event.endTime());
        bind(eventVenueColumn, event -> planning == null ? "" : planning.venueName(event));
        bind(eventStatusColumn, Event::status);
        bind(eventDateColumn, Event::date);
        bind(eventBudgetColumn, Event::budget);
        bind(eventActionsColumn, Function.identity());
        for (var column : List.of(eventIdColumn, eventNameColumn, eventClientColumn, eventTimeColumn, eventVenueColumn)) {
            column.setCellFactory(ignored -> textCell(Function.identity()));
        }
        eventDateColumn.setCellFactory(ignored -> textCell(EventDialogs.DATE::format));
        eventBudgetColumn.setCellFactory(ignored -> textCell(EventDialogs::budgetText));
        eventStatusColumn.setCellFactory(column -> new StatusBadgeCell<>());
        eventActionsColumn.setSortable(false);
        eventActionsColumn.setCellFactory(ignored -> new TableCell<>() {
            private final MenuItem details = new MenuItem("View Details");
            private final MenuItem edit = new MenuItem("Edit");
            private final MenuItem delete = new MenuItem("Delete");
            private final MenuButton menu = new MenuButton("Actions", null,
                    details);

            {
                if (!readOnly) {
                    menu.getItems().addAll(edit, delete);
                    if (planning != null) {
                        MenuItem assign = new MenuItem("Assign Organizer");
                        assign.setOnAction(action -> assignOrganizer(getItem()));
                        menu.getItems().add(2, assign);
                    }
                }
                if (planEvent != null) {
                    MenuItem plan = new MenuItem("Event Planning");
                    plan.setOnAction(action -> planEvent.accept(getItem()));
                    menu.getItems().add(plan);
                }
                menu.getStyleClass().add("client-actions");
                details.setOnAction(action -> EventDialogs.showDetails(eventTable.getScene().getWindow(), getItem(), clients, employees, planning, !readOnly || planEvent != null));
                edit.setOnAction(action -> showEditor(getItem()));
                delete.setOnAction(action -> confirmDelete(getItem()));
            }

            @Override
            protected void updateItem(Event event, boolean empty) {
                super.updateItem(event, empty);
                setGraphic(empty || event == null ? null : menu);
                if (!empty && event != null) {
                    menu.setAccessibleText("Actions for " + event.name());
                }
            }
        });
        eventTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        eventTable.setSortPolicy(table -> {
            refreshTable();
            return true;
        });
        eventTable.widthProperty().addListener((observable, old, width) -> {
            double minimum = eventTable.getColumns().stream().mapToDouble(TableColumn::getMinWidth).sum();
            double extra = Math.max(0, width.doubleValue() - minimum - 20);
            eventNameColumn.setPrefWidth(eventNameColumn.getMinWidth() + extra * 0.4);
            eventClientColumn.setPrefWidth(eventClientColumn.getMinWidth() + extra * 0.3);
            eventVenueColumn.setPrefWidth(eventVenueColumn.getMinWidth() + extra * 0.3);
        });
        Label empty = new Label("No matching events found.");
        empty.getStyleClass().add("management-empty");
        eventTable.setPlaceholder(empty);
        eventStatusFilter.getItems().setAll(ALL_STATUS);
        eventStatusFilter.getItems().addAll(Event.STATUSES);
        eventStatusFilter.setValue(ALL_STATUS);
        eventMonthFilter.setConverter(new StringConverter<>() {
            @Override
            public String toString(YearMonth value) {
                return value == null ? "" : MONTH.format(value);
            }

            @Override
            public YearMonth fromString(String text) {
                return YearMonth.parse(text, MONTH);
            }
        });
        eventSearch.textProperty().addListener((observable, old, value) -> updateFilter());
        eventStatusFilter.valueProperty().addListener((observable, old, value) -> updateFilter());
        eventMonthFilter.valueProperty().addListener((observable, old, value) -> updateFilter());
        events.addListener((ListChangeListener<Event>) change -> {
            refreshSummary(events);
            refreshTable();
        });
        clients.addListener((ListChangeListener<Client>) change -> {
            refreshTable();
            eventTable.refresh();
        });
        refreshSummary(events);
        refreshTable();
    }

    private static <T> TableCell<Event, T> textCell(Function<T, String> formatter) {
        return new TableCell<>() {
            private final Tooltip fullText = new Tooltip();

            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                setTooltip(null);
                if (empty) {
                    setText(null);
                    return;
                }
                String text = item == null ? "" : formatter.apply(item);
                setText(text.isBlank() ? "—" : text);
                if (!text.isBlank()) {
                    fullText.setText(text);
                    setTooltip(fullText);
                }
            }
        };
    }

    private static <T> void bind(TableColumn<Event, T> column,
                                 Function<Event, T> getter) {
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(getter.apply(cell.getValue())));
    }

    private void refreshSummary(ObservableList<Event> events) {
        YearMonth selection = eventMonthFilter.getValue();
        eventMonthFilter.getItems().setAll(events.stream().map(event -> YearMonth.from(event.date())).distinct().sorted().toList());
        eventMonthFilter.setValue(eventMonthFilter.getItems().contains(selection) ? selection : null);
        LocalDate today = LocalDate.now();
        totalEvents.setText(Integer.toString(events.size()));
        upcomingEvents.setText(Long.toString(events.stream().filter(e -> !e.date().isBefore(today) && !e.status().equals("Cancelled")).count()));
        completedEvents.setText(Long.toString(events.stream().filter(e -> e.status().equals("Completed")).count()));
        pendingEvents.setText(Long.toString(events.stream().filter(e -> e.status().equals("Planning")).count()));
    }

    private void updateFilter() {
        refreshTable();
        eventTable.scrollTo(0);
    }

    private void refreshTable() {
        String query = eventSearch.getText().strip().toLowerCase(Locale.ROOT);
        String status = eventStatusFilter.getValue();
        YearMonth month = eventMonthFilter.getValue();
        var results = events.stream().filter(event -> (status == null || status.equals(ALL_STATUS) || status.equals(event.status()))
                && (month == null || month.equals(YearMonth.from(event.date())))
                && List.of(event.name(), event.id(), EventDialogs.clientName(clients, event.clientKey()), planning == null ? "" : planning.venueName(event))
                .stream().anyMatch(value -> value.toLowerCase(Locale.ROOT).contains(query)));
        var comparator = eventTable.getComparator();
        eventTable.getItems().setAll((comparator == null ? results : results.sorted(comparator)).toList());
    }

    @FXML private void clearEventFilters() {
        eventSearch.clear();
        eventStatusFilter.setValue(ALL_STATUS);
        eventMonthFilter.setValue(null);
    }

    @FXML private void addEvent() {
        if (createEvent != null) createEvent.run();
        else showEditor(null);
    }

    private void showEditor(Event existing) {
        if (readOnly) {
            return;
        }
        LocalDate today = LocalDate.now();
        YearMonth month = eventMonthFilter.getValue();
        LocalDate initialDate = month == null || month.equals(YearMonth.from(today)) ? today : month.atDay(1);
        EventDialogs.edit(eventTable.getScene().getWindow(), existing, initialDate, events, clients, employees, venues, planning).ifPresent(event -> {
            int row = eventTable.getItems().indexOf(event);
            if (row >= 0) {
                eventTable.getSelectionModel().select(row);
                eventTable.scrollTo(row);
            }
        });
    }

    private void assignOrganizer(Event event) {
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        Dialog<Boolean> dialog = ManagementDialogs.open(eventTable.getScene().getWindow(), "Assign Organizer", save, ButtonType.CANCEL);
        ComboBox<String> choice = new ComboBox<>();
        List<Employee> organizers = employees.stream().filter(employee -> Employee.ACTIVE.equals(employee.status())
                && Employee.ORGANIZER.equals(employee.role())).toList();
        organizers.forEach(employee -> choice.getItems().add(employee.fullName() + " · " + employee.id()));
        choice.getSelectionModel().select(0);
        for (int i = 0; i < organizers.size(); i++) {
            if (organizers.get(i).key().equals(planning.organizerKey(event))) choice.getSelectionModel().select(i);
        }
        choice.getStyleClass().add("dashboard-picker");
        var form = ManagementDialogs.fields();
        form.addRow(0, new Label("Organizer"), choice);
        dialog.getDialogPane().setContent(form);
        dialog.setResultConverter(button -> button == save);
        if (dialog.showAndWait().orElse(false)) {
            int selected = choice.getSelectionModel().getSelectedIndex();
            if (selected >= 0) planning.assign(event, organizers.get(selected));
            eventTable.refresh();
        }
    }

    private void confirmDelete(Event event) {
        if (readOnly) {
            return;
        }
        ButtonType delete = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        if (planning != null && planning.hasDependencies(event)) {
            ManagementDialogs.blocked(eventTable.getScene().getWindow(), "Delete Event",
                    "This event has tickets or vendor bookings. You can cancel it to preserve its history.");
            return;
        }
        Dialog<ButtonType> dialog = ManagementDialogs.open(eventTable.getScene().getWindow(), "Delete Event", delete, ButtonType.CANCEL);
        Label message = new Label("Are you sure you want to delete " + event.name() + "?");
        message.setWrapText(true);
        message.getStyleClass().add("client-delete-message");
        dialog.getDialogPane().setContent(message);
        ((Button) dialog.getDialogPane().lookupButton(delete)).setDefaultButton(false);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        dialog.showAndWait().filter(delete::equals).ifPresent(button -> {
            planning.deleteEvent(event);
        });
    }
}
