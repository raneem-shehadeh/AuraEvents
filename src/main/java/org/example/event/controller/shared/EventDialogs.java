package org.example.event.controller.shared;

import org.example.event.model.Client;
import org.example.event.util.Money;
import org.example.event.model.Employee;

import javafx.collections.FXCollections;
import javafx.event.ActionEvent;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;
import javafx.stage.Window;
import javafx.util.StringConverter;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import org.example.event.model.Event;

public final class EventDialogs {
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH);

    public static Optional<Event> edit(Window owner, Event existing, LocalDate initialDate, List<Event> events,
                                List<Client> clients, List<Employee> employees) {
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        Dialog<Event> dialog = ManagementDialogs.open(owner, existing == null ? "Add Event" : "Edit Event", save, ButtonType.CANCEL);
        String id = existing == null ? Event.nextId(events) : existing.id();
        TextField name = new TextField(existing == null ? "" : existing.name());
        DatePicker date = new DatePicker(existing == null ? initialDate : existing.date());
        date.setEditable(false);
        ComboBox<String> type = choices(Event.TYPES, Function.identity());
        type.setValue(existing == null ? null : existing.type());
        ComboBox<String> status = choices(Event.STATUSES, Function.identity());
        status.setValue(existing == null ? "Confirmed" : existing.status());
        ComboBox<Client> client = choices(clients, Client::name);
        client.setValue(existing == null ? null : client(clients, existing.clientKey()));
        ComboBox<Optional<Employee>> employee = choices(java.util.stream.Stream.concat(
                java.util.stream.Stream.of(Optional.<Employee>empty()),
                employees.stream().map(Optional::of)).toList(),
                value -> value.map(Employee::fullName).orElse("Unassigned"));
        employee.setValue(Optional.ofNullable(existing == null ? null : employee(employees, existing.employeeKey())));
        ComboBox<String> venue = new ComboBox<>(FXCollections.observableArrayList(events.stream().map(Event::venue)
                .filter(value -> !value.isBlank()).distinct().sorted().toList()));
        venue.setEditable(true);
        venue.setValue(existing == null ? "" : existing.venue());
        TextField budget = new TextField(existing == null || existing.budget() == null ? "" : existing.budget().toPlainString());
        Label error = new Label();
        error.setWrapText(true);
        error.getStyleClass().add("client-form-error");

        GridPane form = ManagementDialogs.fields();
        form.getStyleClass().add("client-edit-form");
        addFields(form, List.of(ManagementDialogs.value(id), name, client, type, date, venue, status, budget, employee));
        form.add(error, 0, 9, 2, 1);
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().lookupButton(save).addEventFilter(ActionEvent.ACTION, action -> {
            String text = validate(name.getText(), client.getValue(), type.getValue(), date.getValue(),
                    venue.getEditor().getText(), status.getValue(), budget.getText().strip());
            if (!text.isEmpty()) {
                error.setText(text);
                action.consume();
            }
        });
        dialog.setResultConverter(button -> button == save
                ? new Event(id, name.getText().strip(), date.getValue(), status.getValue(), type.getValue(),
                        client.getValue().key(), employee.getValue().map(Employee::key).orElse(null),
                        venue.getEditor().getText().strip(), new BigDecimal(budget.getText().strip()),
                        existing == null ? UUID.randomUUID() : existing.key())
                : null);
        return dialog.showAndWait();
    }

    private static String validate(String name, Client client, String type, LocalDate date,
                                   String venue, String status, String budget) {
        if (name.isBlank() || client == null || type == null || venue.isBlank() || status == null) {
            return "Enter a name and venue, and choose a client, type, and status.";
        }
        if (date == null || date.getYear() < 1900 || date.getYear() > 9999) {
            return "Choose a valid event date.";
        }
        if (!budget.matches("[0-9]{1,12}(\\.[0-9]{1,2})?")) {
            return "Enter a non-negative budget with up to two decimal places.";
        }
        return "";
    }

    public static void showDetails(Window owner, Event event, List<Client> clients, List<Employee> employees) {
        Dialog<ButtonType> dialog = ManagementDialogs.open(owner, "Event Details", ButtonType.CLOSE);
        GridPane details = ManagementDialogs.fields();
        Label status = new Label();
        StatusBadgeCell.styleBadge(status, event.status());
        Employee assigned = employee(employees, event.employeeKey());
        addFields(details, List.of(ManagementDialogs.value(event.id()), ManagementDialogs.value(event.name()),
                ManagementDialogs.value(clientName(clients, event.clientKey())), ManagementDialogs.value(event.type()),
                ManagementDialogs.value(DATE.format(event.date())), ManagementDialogs.value(event.venue()), status,
                ManagementDialogs.value(budgetText(event.budget())),
                ManagementDialogs.value(assigned == null ? "" : assigned.fullName())));
        dialog.getDialogPane().setContent(details);
        dialog.showAndWait();
    }

    public static String clientName(List<Client> clients, UUID key) {
        Client client = client(clients, key);
        return client == null ? "" : client.name();
    }

    public static String budgetText(BigDecimal budget) {
        return Money.format(budget);
    }

    private static Client client(List<Client> clients, UUID key) {
        return clients.stream().filter(value -> value.key().equals(key)).findFirst().orElse(null);
    }

    private static Employee employee(List<Employee> employees, UUID key) {
        return employees.stream().filter(value -> value.key().equals(key)).findFirst().orElse(null);
    }

    private static <T> ComboBox<T> choices(List<T> items, Function<T, String> display) {
        ComboBox<T> combo = new ComboBox<>(FXCollections.observableArrayList(items));
        combo.setConverter(new StringConverter<>() {
            @Override public String toString(T value) {
                return value == null ? "" : display.apply(value);
            }

            @Override public T fromString(String text) {
                return items.stream().filter(value -> display.apply(value).equals(text)).findFirst().orElse(null);
            }
        });
        return combo;
    }

    private static void addFields(GridPane form, List<? extends Region> values) {
        List<String> names = List.of("ID", "Event Name", "Client", "Type", "Date", "Venue", "Status", "Budget", "Employee");
        for (int index = 0; index < names.size(); index++) {
            Region value = values.get(index);
            Label label = new Label(names.get(index));
            label.setLabelFor(value);
            if (!value.getStyleClass().contains("event-status-badge")) {
                value.setMaxWidth(Double.MAX_VALUE);
            }
            form.addRow(index, label, value);
        }
    }
}
