package org.example.event.controller.shared;

import org.example.event.model.Employee;
import org.example.event.model.Role;
import org.example.event.dao.EventDAO;
import org.example.event.util.Navigation;
import javafx.collections.FXCollections;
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

    private final ObservableList<Event> events = FXCollections.observableArrayList();
    private java.util.Map<Integer, EventDAO.Row> records = java.util.Map.of();
    private final EventDAO dao = new EventDAO();
    private final Label placeholder = new Label("No matching events found.");
    private Navigation navigation;
    private Runnable createEvent;
    private java.util.function.Consumer<Event> openPlanning;
    private Role role;
    private int request;

    public void configure(Navigation navigation, Runnable organizerCreate) {
        configure(navigation, organizerCreate, null);
    }

    public void configure(Navigation navigation, Runnable organizerCreate, java.util.function.Consumer<Event> openPlanning) {
        this.openPlanning = openPlanning;
        this.navigation = navigation;
        this.createEvent = organizerCreate;
        role = navigation.currentUser().role();
        bind(eventIdColumn, Event::id);
        bind(eventNameColumn, Event::name);
        bind(eventClientColumn, event -> clientName(event));
        bind(eventTimeColumn, event -> event.startTime() + " – " + event.endTime());
        bind(eventVenueColumn, event -> venueName(event));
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
                if (role == Role.MANAGER) {
                    MenuItem assign = new MenuItem("Assign Organizer");
                    assign.setOnAction(action -> assignOrganizer(getItem()));
                    menu.getItems().addAll(edit, assign, delete);
                } else if (role == Role.ORGANIZER && openPlanning != null) {
                    menu.getItems().add(edit);
                    MenuItem plan = new MenuItem("Event Planning");
                    plan.setOnAction(action -> { if (getItem() != null) openPlanning.accept(getItem()); });
                    menu.getItems().add(plan);
                }
                menu.getStyleClass().add("client-actions");
                details.setOnAction(action -> showDetails(getItem()));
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
        placeholder.getStyleClass().add("management-empty");
        eventTable.setPlaceholder(placeholder);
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
        refreshSummary(events);
        refreshTable();
    }

    public void reload(Integer selectedId) {
        int token = ++request;
        var actor = navigation.currentUser();
        var scene = eventTable.getScene();
        placeholder.setText("Loading events…");
        navigation.manage(scene, () -> dao.list(actor), rows -> {
            if (token != request) return;
            records = rows.stream().collect(java.util.stream.Collectors.toMap(row -> row.event().key(), Function.identity()));
            placeholder.setText("No matching events found.");
            events.setAll(rows.stream().map(EventDAO.Row::event).toList());
            if (selectedId != null) {
                eventTable.getItems().stream().filter(event -> selectedId.equals(event.key())).findFirst().ifPresent(event -> {
                    eventTable.getSelectionModel().select(event);
                    eventTable.scrollTo(event);
                });
            }
        }, error -> {
            if (token != request) return;
            events.clear();
            records = java.util.Map.of();
            placeholder.setText(error);
        });
    }

    private String clientName(Event event) {
        var row = records.get(event.key());
        return row == null ? "" : row.client();
    }

    private String venueName(Event event) {
        var row = records.get(event.key());
        return row == null ? "" : row.venue();
    }

    private void showDetails(Event event) {
        if (event == null) return;
        var scene = eventTable.getScene();
        var actor = navigation.currentUser();
        navigation.manage(scene, () -> dao.findDetails(actor, event.key()), details -> {
            if (scene == eventTable.getScene()) EventDialogs.showDetails(scene.getWindow(), details, role != Role.EMPLOYEE);
        }, error -> feedback(scene, "Event Details", error));
    }

    private void feedback(javafx.scene.Scene scene, String title, String error) {
        if (navigation.currentUser() != null && scene == eventTable.getScene()) {
            ManagementDialogs.blocked(scene.getWindow(), title, error);
        }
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
        LocalDate today = EventDAO.today();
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
                && List.of(event.name(), event.id(), clientName(event), venueName(event))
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
        if (role != Role.MANAGER && (role != Role.ORGANIZER || existing == null)) return;
        LocalDate today = EventDAO.today();
        YearMonth month = eventMonthFilter.getValue();
        LocalDate initialDate = month == null || month.equals(YearMonth.from(today)) ? today : month.atDay(1);
        var scene = eventTable.getScene();
        var actor = navigation.currentUser();
        navigation.manage(scene, () -> dao.formChoices(actor), choices -> {
            if (scene == eventTable.getScene()) {
                EventDialogs.edit(scene, navigation, dao, existing, initialDate, choices).ifPresent(event -> reload(event.key()));
            }
        }, error -> feedback(scene, "Event", error));
    }

    private void assignOrganizer(Event event) {
        if (event == null) return;
        var scene = eventTable.getScene();
        var actor = navigation.currentUser();
        navigation.manage(scene, () -> dao.formChoices(actor), choices -> {
            if (scene != eventTable.getScene()) return;
            var organizers = choices.organizers();
            ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
            Dialog<Event> dialog = ManagementDialogs.open(scene.getWindow(), "Assign Organizer", save, ButtonType.CANCEL);
            ComboBox<String> choice = new ComboBox<>();
            organizers.forEach(employee -> choice.getItems().add(employee.fullName() + " · " + employee.id()));
            choice.getSelectionModel().select(0);
            for (int i = 0; i < organizers.size(); i++) {
                if (organizers.get(i).key().equals(event.organizerId())) choice.getSelectionModel().select(i);
            }
            choice.getStyleClass().add("dashboard-picker");
            var form = ManagementDialogs.fields();
            var error = new Label();
            error.getStyleClass().add("client-form-error");
            error.setWrapText(true);
            form.addRow(0, new Label("Organizer"), choice);
            form.add(error, 0, 1, 2, 1);
            dialog.getDialogPane().setContent(form);
            ManagementDialogs.saveAsync(dialog, save, error, scene, navigation, () -> {
                int selected = choice.getSelectionModel().getSelectedIndex();
                if (selected < 0) throw new IllegalArgumentException("Select an active organizer.");
                Employee organizer = organizers.get(selected);
                return () -> dao.assignOrganizer(actor, event, organizer.key());
            });
            dialog.showAndWait().ifPresent(updated -> reload(updated.key()));
        }, error -> feedback(scene, "Assign Organizer", error));
    }

    private void confirmDelete(Event event) {
        if (event == null || role != Role.MANAGER) return;
        var scene = eventTable.getScene();
        var actor = navigation.currentUser();
        navigation.manage(scene, () -> dao.checkDependencies(actor, event), blocked -> {
            if (scene != eventTable.getScene()) return;
            if (blocked) {
                feedback(scene, "Delete Event", EventDAO.deletionMessage(event));
                return;
            }
            ButtonType delete = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
            Dialog<Event> dialog = ManagementDialogs.open(scene.getWindow(), "Delete Event", delete, ButtonType.CANCEL);
            Label message = new Label("Are you sure you want to delete " + event.name() + "?");
            message.setWrapText(true);
            message.getStyleClass().add("client-delete-message");
            Label error = new Label();
            error.getStyleClass().add("client-form-error");
            error.setWrapText(true);
            dialog.getDialogPane().setContent(new javafx.scene.layout.VBox(8, message, error));
            ((Button) dialog.getDialogPane().lookupButton(delete)).setDefaultButton(false);
            ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
            ManagementDialogs.saveAsync(dialog, delete, error, scene, navigation, () -> () -> dao.delete(actor, event));
            dialog.showAndWait().ifPresent(deleted -> reload(null));
        }, error -> feedback(scene, "Delete Event", error));
    }
}
