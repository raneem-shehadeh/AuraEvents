package org.example.event.controller.shared;

import org.example.event.model.Client;
import org.example.event.util.Money;
import org.example.event.model.Employee;

import javafx.event.ActionEvent;
import javafx.collections.FXCollections;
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
import java.util.function.Function;

import org.example.event.model.Event;
import org.example.event.model.Venue;
import org.example.event.util.EventPlanning;
import org.example.event.util.SchemaValidation;

public final class EventDialogs {
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH);

    public static Optional<Event> edit(Window owner, Event existing, LocalDate initialDate, List<Event> events,
                                List<Client> clients, List<Employee> employees, List<Venue> venues, EventPlanning planning) {
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        Dialog<Event> dialog = ManagementDialogs.open(owner, existing == null ? "Add Event" : "Edit Event", save, ButtonType.CANCEL);
        int id = existing == null ? org.example.event.util.DemoIds.next() : existing.key();
        TextField name = new TextField(existing == null ? "" : existing.name());
        DatePicker date = new DatePicker(existing == null ? initialDate : existing.date());
        date.setEditable(false);
        ComboBox<String> status = choices(Event.STATUSES, Function.identity());
        status.setValue(existing == null ? "Planning" : existing.status());
        ComboBox<Client> client = choices(clients, Client::name);
        client.setValue(existing == null ? null : client(clients, existing.clientKey()));
        ComboBox<Venue> venue = choices(venues, Venue::name);
        if (existing != null) venues.stream().filter(row -> row.venueId() == existing.venueId()).findFirst().ifPresent(venue::setValue);
        ComboBox<Employee> organizer = choices(employees.stream().filter(row -> Employee.ACTIVE.equals(row.status())
                && Employee.ORGANIZER.equals(row.role())).toList(), Employee::fullName);
        if (existing != null) organizer.setValue(employee(employees, planning.organizerKey(existing)));
        TextField start = new TextField(existing == null ? "" : existing.startTime().toString());
        TextField end = new TextField(existing == null ? "" : existing.endTime().toString());
        start.setPromptText("HH:mm");
        end.setPromptText("HH:mm");
        TextField budget = new TextField(existing == null || existing.budget() == null ? "" : existing.budget().toPlainString());
        Label error = new Label();
        error.setWrapText(true);
        error.getStyleClass().add("client-form-error");

        GridPane form = ManagementDialogs.fields();
        form.getStyleClass().add("client-edit-form");
        addFields(form, List.of(ManagementDialogs.value(Event.formatId(id)), name, client, date, venue, status, budget));
        form.addRow(7, new Label("Organizer"), organizer);
        form.addRow(8, new Label("Start time"), start);
        form.addRow(9, new Label("End time"), end);
        form.add(error, 0, 10, 2, 1);
        dialog.getDialogPane().setContent(form);
        dialog.setResultConverter(button -> null);
        dialog.getDialogPane().lookupButton(save).addEventFilter(ActionEvent.ACTION, action -> {
            action.consume();
            try {
                if (client.getValue() == null || date.getValue() == null || status.getValue() == null
                        || venue.getValue() == null || organizer.getValue() == null) throw new IllegalArgumentException("Choose a client, date, venue, organizer, and status.");
                Event event = new Event(id, SchemaValidation.required(name.getText(), "an event name"), date.getValue(),
                        status.getValue(), client.getValue().key(),
                        venue.getValue().venueId(), organizer.getValue().key(), SchemaValidation.money(budget.getText()),
                        existing != null && existing.venueId() == venue.getValue().venueId()
                                ? existing.agreedVenueCost() : venue.getValue().rentalCost(),
                        existing == null ? BigDecimal.ZERO : existing.clientPaidAmount(),
                        SchemaValidation.time(start.getText()), SchemaValidation.time(end.getText()));
                planning.saveManagerEvent(event, existing, venue.getValue(), organizer.getValue());
                dialog.setResult(event);
                dialog.close();
            } catch (IllegalArgumentException exception) {
                error.setText(exception.getMessage());
            }
        });
        return dialog.showAndWait();
    }

    public static void showDetails(Window owner, Event event, List<Client> clients, List<Employee> employees,
                                   org.example.event.util.EventPlanning planning, boolean showAccounting) {
        Dialog<ButtonType> dialog = ManagementDialogs.open(owner, "Event Details", ButtonType.CLOSE);
        GridPane details = ManagementDialogs.fields();
        Label status = new Label();
        StatusBadgeCell.styleBadge(status, event.status());
        addFields(details, List.of(ManagementDialogs.value(event.id()), ManagementDialogs.value(event.name()),
                ManagementDialogs.value(clientName(clients, event.clientKey())),
                ManagementDialogs.value(DATE.format(event.date())), ManagementDialogs.value(planning == null ? "" : planning.venueName(event)), status,
                ManagementDialogs.value(budgetText(event.budget()))));
        if (planning != null) {
            Employee organizer = employee(employees, planning.organizerKey(event));
            details.addRow(8, new Label("Organizer"), ManagementDialogs.value(organizer == null ? "Unassigned" : organizer.fullName()));
            details.addRow(9, new Label("Planning status"), ManagementDialogs.value(planning.progress(event)));
            String schedule = String.join("\n", planning.bookingDetails(event));
            details.addRow(10, new Label("Scheduled vendors"), ManagementDialogs.value(schedule.isEmpty() ? "None" : schedule));
            details.addRow(11, new Label("Vendor booking total"),
                    ManagementDialogs.value(budgetText(planning.vendorTotal(event))));
            if (showAccounting) {
                details.addRow(12, new Label("Agreed venue cost"), ManagementDialogs.value(budgetText(event.agreedVenueCost())));
                details.addRow(13, new Label("Client paid"), ManagementDialogs.value(budgetText(event.clientPaidAmount())));
                details.addRow(14, new Label("Payment status"), ManagementDialogs.value(event.paymentStatus()));
            }
        }
        details.addRow(7, new Label("Event times"), ManagementDialogs.value(event.startTime() + " – " + event.endTime()));
        dialog.getDialogPane().setContent(details);
        dialog.showAndWait();
    }

    public static String clientName(List<Client> clients, Integer key) {
        Client client = client(clients, key);
        return client == null ? "" : client.name();
    }

    public static String budgetText(BigDecimal budget) {
        return Money.format(budget);
    }

    private static Client client(List<Client> clients, Integer key) {
        return clients.stream().filter(value -> value.key().equals(key)).findFirst().orElse(null);
    }

    private static Employee employee(List<Employee> employees, Integer key) {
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
        List<String> names = List.of("ID", "Event Name", "Client", "Date", "Venue", "Status", "Budget");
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
