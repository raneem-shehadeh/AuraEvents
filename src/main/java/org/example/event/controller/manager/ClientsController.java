package org.example.event.controller.manager;

import org.example.event.model.Client;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.model.Event;
import org.example.event.controller.shared.StatusBadgeCell;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.event.ActionEvent;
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
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.regex.Pattern;

public class ClientsController {
    private static final String ALL_STATUSES = "All Clients";
    private static final Pattern EMAIL = Pattern.compile("[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+");
    private static final DateTimeFormatter EVENT_DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", java.util.Locale.ENGLISH);

    @FXML private TextField searchField;
    @FXML private ComboBox<String> statusFilter;
    @FXML private TableView<Client> clientTable;
    @FXML private TableColumn<Client, String> idColumn, nameColumn, phoneColumn, emailColumn, addressColumn,
            contactColumn, statusColumn;
    @FXML private TableColumn<Client, Integer> eventsColumn;
    @FXML private TableColumn<Client, Client> actionsColumn;
    @FXML private Label loyalName1, loyalName2, loyalName3, loyalValue1, loyalValue2, loyalValue3;
    @FXML private Label recentName1, recentName2, recentName3, recentValue1, recentValue2, recentValue3;

    private org.example.event.util.ApplicationData data;
    private ObservableList<Client> clients;
    private ObservableList<Event> scheduledEvents;

    @FXML
    private void initialize() {
        bindColumn(idColumn, Client::id);
        bindColumn(nameColumn, Client::name);
        bindColumn(phoneColumn, Client::phone);
        bindColumn(emailColumn, Client::email);
        bindColumn(addressColumn, Client::address);
        bindColumn(contactColumn, Client::contact);
        bindColumn(eventsColumn, this::eventCount);
        bindColumn(statusColumn, this::activity);
        statusColumn.setCellFactory(column -> new StatusBadgeCell<>());
        bindColumn(actionsColumn, Function.identity());
        actionsColumn.setSortable(false);
        actionsColumn.setCellFactory(column -> new TableCell<>() {
            private final MenuItem details = new MenuItem("View Details");
            private final MenuItem edit = new MenuItem("Edit");
            private final MenuItem delete = new MenuItem("Delete");
            private final MenuButton menu = new MenuButton("Actions", null, details, edit, delete);
            private final Tooltip actionHint = new Tooltip();

            {
                menu.getStyleClass().add("client-actions");
                menu.setTooltip(actionHint);
                details.setOnAction(event -> showClientDetails(getItem()));
                edit.setOnAction(event -> showClientForm(getItem()));
                delete.setOnAction(event -> deleteClient(getItem()));
            }

            @Override
            protected void updateItem(Client client, boolean empty) {
                super.updateItem(client, empty);
                if (organizerMode) menu.getItems().remove(delete);
                setGraphic(empty || client == null ? null : menu);
                if (client != null) {
                    String description = "Actions for " + client.name();
                    menu.setAccessibleText(description);
                    actionHint.setText(description);
                }
            }
        });

        for (var column : List.of(idColumn, nameColumn, phoneColumn, emailColumn, addressColumn, contactColumn)) {
            column.setCellFactory(ignored -> new TableCell<>() {
                private final Tooltip fullText = new Tooltip();

                @Override
                protected void updateItem(String value, boolean empty) {
                    super.updateItem(value, empty);
                    setText(empty ? null : value);
                    if (empty || value == null || value.isBlank()) {
                        setTooltip(null);
                    } else {
                        fullText.setText(value);
                        setTooltip(fullText);
                    }
                }
            });
        }
        clientTable.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        clientTable.widthProperty().addListener((observable, previous, width) -> sizeTextColumns(width.doubleValue()));
        clientTable.setPlaceholder(new Label("No matching clients found."));

        statusFilter.getItems().setAll(ALL_STATUSES, "Has events", "No events");
        statusFilter.setValue(ALL_STATUSES);
        searchField.textProperty().addListener((observable, oldValue, newValue) -> refreshFromTop());
        statusFilter.valueProperty().addListener((observable, oldValue, newValue) -> refreshFromTop());
    }

    public void setData(org.example.event.util.ApplicationData data) {
        this.data = data;
        clients = data.clients;
        ObservableList<Event> events = scheduledEvents = data.events;
        clientTable.setSortPolicy(table -> {
            refreshTable();
            return true;
        });
        clients.addListener((ListChangeListener<Client>) change -> refreshClientData());
        events.addListener((ListChangeListener<Event>) change -> refreshClientData());
        refreshClientData();
    }

    private void refreshClientData() {
        refreshTable();
        clientTable.refresh();
        refreshCards();
    }

    private int eventCount(Client client) {
        return (int) scheduledEvents.stream()
                .filter(event -> client.key().equals(event.clientKey())).count();
    }

    private String activity(Client client) {
        return eventCount(client) == 0 ? "No events" : "Has events";
    }

    private LocalDate lastEvent(Client client) {
        return scheduledEvents.stream().filter(event -> client.key().equals(event.clientKey()))
                .filter(event -> !event.date().isAfter(LocalDate.now()))
                .map(Event::date).max(Comparator.naturalOrder()).orElse(null);
    }

    private void sizeTextColumns(double tableWidth) {
        double minimumWidth = clientTable.getColumns().stream().mapToDouble(TableColumn::getMinWidth).sum();
        // Leave space for the table border and the vertical scrollbar at shorter window heights.
        double extra = Math.max(0, tableWidth - minimumWidth - 20);
        nameColumn.setPrefWidth(nameColumn.getMinWidth() + extra * 0.25);
        emailColumn.setPrefWidth(emailColumn.getMinWidth() + extra * 0.35);
        addressColumn.setPrefWidth(addressColumn.getMinWidth() + extra * 0.15);
        contactColumn.setPrefWidth(contactColumn.getMinWidth() + extra * 0.25);
    }

    private static <T> void bindColumn(TableColumn<Client, T> column, Function<Client, T> getter) {
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(getter.apply(cell.getValue())));
    }

    private void refreshFromTop() {
        refreshTable();
        clientTable.scrollTo(0);
    }

    private void refreshTable() {
        String query = searchField.getText().strip().toLowerCase(Locale.ROOT);
        String status = statusFilter.getValue();
        var results = clients.stream().filter(client ->
                (status == null || ALL_STATUSES.equals(status) || status.equals(activity(client)))
                && (contains(client.name(), query) || contains(client.id(), query)
                    || contains(client.email(), query) || contains(client.phone(), query)));
        Comparator<Client> comparator = clientTable.getComparator();
        clientTable.getItems().setAll((comparator == null ? results : results.sorted(comparator)).toList());
    }

    private static boolean contains(String value, String query) {
        return value.toLowerCase(Locale.ROOT).contains(query);
    }

    private void refreshCards() {
        var loyal = clients.stream().filter(client -> eventCount(client) > 1)
                .sorted(Comparator.comparingInt(this::eventCount).reversed()).limit(3).toList();
        var recent = clients.stream().filter(client -> lastEvent(client) != null)
                .sorted(Comparator.comparing(this::lastEvent).reversed()).limit(3).toList();
        fillCards(loyal, List.of(loyalName1, loyalName2, loyalName3), List.of(loyalValue1, loyalValue2, loyalValue3),
                client -> eventCount(client) + " Events");
        fillCards(recent, List.of(recentName1, recentName2, recentName3), List.of(recentValue1, recentValue2, recentValue3),
                client -> "Event: " + EVENT_DATE.format(lastEvent(client)));
    }

    private static void fillCards(List<Client> entries, List<Label> names, List<Label> values,
                                  Function<Client, String> detail) {
        for (int i = 0; i < names.size(); i++) {
            Client client = i < entries.size() ? entries.get(i) : null;
            names.get(i).setText(client == null ? "—" : client.name());
            values.get(i).setText(client == null ? "" : detail.apply(client));
        }
    }

    @FXML
    private void clearFilters() {
        searchField.clear();
        statusFilter.setValue(ALL_STATUSES);
        refreshFromTop();
    }

    @FXML
    public void addClient() {
        showClientForm(null);
    }

    private void showClientForm(Client existing) {
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        Dialog<Client> dialog = ManagementDialogs.open(clientTable.getScene().getWindow(), existing == null ? "Add Client" : "Edit Client", save, ButtonType.CANCEL);

        TextField id = new TextField(existing == null ? "Generated on save" : existing.id());
        id.setEditable(false);
        TextField name = new TextField(existing == null ? "" : existing.name());
        TextField phone = new TextField(existing == null ? "" : existing.phone());
        TextField email = new TextField(existing == null ? "" : existing.email());
        TextField address = new TextField(existing == null ? "" : existing.address());
        TextField contact = new TextField(existing == null ? "" : existing.contact());
        Label error = new Label();
        error.getStyleClass().add("client-form-error");
        error.setWrapText(true);
        GridPane form = ManagementDialogs.fields();
        form.getStyleClass().add("client-edit-form");
        form.addRow(0, new Label("ID"), id);
        form.addRow(1, new Label("Name"), name);
        form.addRow(2, new Label("Phone"), phone);
        form.addRow(3, new Label("Email"), email);
        form.addRow(4, new Label("Address"), address);
        form.addRow(5, new Label("Contact Person"), contact);
        form.add(error, 0, 6, 2, 1);
        for (Region input : List.of(id, name, phone, email, address, contact)) {
            input.setMaxWidth(Double.MAX_VALUE);
        }
        dialog.getDialogPane().setContent(form);

        dialog.getDialogPane().lookupButton(save).addEventFilter(ActionEvent.ACTION, event -> {
            String message = validate(name.getText().strip(), phone.getText().strip(), email.getText().strip(),
                    address.getText().strip(), contact.getText().strip());
            if (!message.isEmpty()) {
                error.setText(message);
                event.consume();
            }
        });
        dialog.setResultConverter(button -> button == save
                ? new Client(existing == null ? org.example.event.util.DemoIds.next() : existing.key(),
                        name.getText().strip(), phone.getText().strip(), email.getText().strip(),
                        address.getText().strip(), contact.getText().strip())
                : null);

        dialog.showAndWait().ifPresent(client -> {
            try {
                data.saveClient(existing, client);
            } catch (IllegalArgumentException failure) {
                ManagementDialogs.blocked(clientTable.getScene().getWindow(), "Save Client", failure.getMessage());
                return;
            }
            if (existing == null) {
                int index = clientTable.getItems().indexOf(client);
                if (index >= 0) {
                    clientTable.getSelectionModel().select(client);
                    clientTable.scrollTo(index);
                }
            }
        });
    }

    private void showClientDetails(Client client) {
        Dialog<ButtonType> dialog = ManagementDialogs.open(clientTable.getScene().getWindow(), "Client Details", ButtonType.CLOSE);
        GridPane details = ManagementDialogs.fields();
        details.addRow(0, new Label("ID"), ManagementDialogs.value(client.id()));
        details.addRow(1, new Label("Name"), ManagementDialogs.value(client.name()));
        details.addRow(2, new Label("Phone"), ManagementDialogs.value(client.phone()));
        details.addRow(3, new Label("Email"), ManagementDialogs.value(client.email()));
        details.addRow(4, new Label("Address"), ManagementDialogs.value(client.address()));
        details.addRow(5, new Label("Contact Person"), ManagementDialogs.value(client.contact()));
        details.addRow(6, new Label("Events"), ManagementDialogs.value(Integer.toString(eventCount(client))));
        dialog.getDialogPane().setContent(details);
        dialog.showAndWait();
    }



    private String validate(String name, String phone, String email, String address, String contact) {
        if (address.isBlank() || contact.isBlank()) return "Enter an address and contact person.";
        if (name.isEmpty()) {
            return "Enter a client name.";
        }
        if (!phone.matches("\\+?[0-9(). -]+") || !phone.replaceAll("[^0-9]", "").matches("[0-9]{7,15}")) {
            return "Enter a phone number with 7 to 15 digits.";
        }
        if (!EMAIL.matcher(email).matches()) {
            return "Enter a valid email address.";
        }
        return "";
    }

    private boolean organizerMode;

    public void restrictToOrganizer() {
        organizerMode = true;
    }

    private void deleteClient(Client client) {
        if (client != null && scheduledEvents.stream().anyMatch(event -> client.key().equals(event.clientKey()))) {
            ManagementDialogs.blocked(clientTable.getScene().getWindow(), "Delete Client",
                    "This client is referenced by an event.");
            return;
        }
        if (organizerMode) return;
        ButtonType delete = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        Dialog<ButtonType> confirmation = ManagementDialogs.open(clientTable.getScene().getWindow(), "Delete Client", delete, ButtonType.CANCEL);
        Label question = new Label("Are you sure you want to delete " + client.name() + "?");
        question.setWrapText(true);
        question.getStyleClass().add("client-delete-message");
        confirmation.getDialogPane().setContent(question);
        ((Button) confirmation.getDialogPane().lookupButton(delete)).setDefaultButton(false);
        ((Button) confirmation.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        confirmation.showAndWait().filter(delete::equals).ifPresent(button -> {
            try {
                data.deleteClient(client);
            } catch (IllegalArgumentException failure) {
                ManagementDialogs.blocked(clientTable.getScene().getWindow(), "Delete Client", failure.getMessage());
            }
        });
    }

}
