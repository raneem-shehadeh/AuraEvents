package org.example.event.controller.shared;

import org.example.event.model.Client;
import org.example.event.util.Money;
import org.example.event.model.Employee;

import javafx.scene.Scene;
import org.example.event.dao.EventDAO;
import org.example.event.util.Navigation;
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
import org.example.event.util.SchemaValidation;

public final class EventDialogs {
    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH);

    public static Optional<Event> edit(Scene scene, Navigation navigation, EventDAO dao, Event existing,
                                       LocalDate initialDate, EventDAO.Choices choices) {
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        Dialog<Event> dialog = ManagementDialogs.open(scene.getWindow(), existing == null ? "Add Event" : "Edit Event", save, ButtonType.CANCEL);
        boolean organizerEdit = existing != null && navigation.currentUser().role() == org.example.event.model.Role.ORGANIZER;
        Integer id = existing == null ? null : existing.key();
        var clients = choices.clients();
        var venues = choices.venues();
        var employees = choices.organizers();
        TextField name = new TextField(existing == null ? "" : existing.name());
        DatePicker date = new DatePicker(existing == null ? initialDate : existing.date());
        date.setEditable(false);
        ComboBox<String> status = choices(Event.allowedStatuses(existing == null ? null : existing.status()), Function.identity());
        status.setValue(existing == null ? "Planning" : existing.status());
        ComboBox<Client> client = choices(clients, Client::name);
        client.setValue(existing == null ? null : client(clients, existing.clientKey()));
        ComboBox<Venue> venue = choices(venues, Venue::name);
        if (existing != null) venues.stream().filter(row -> row.venueId() == existing.venueId()).findFirst().ifPresent(venue::setValue);
        ComboBox<Employee> organizer = choices(employees.stream().filter(row -> Employee.ACTIVE.equals(row.status())
                && Employee.ORGANIZER.equals(row.role())).toList(), Employee::fullName);
        if (existing != null) {
            if (organizerEdit) organizer.getItems().setAll(navigation.profile());
            organizer.setValue(organizerEdit ? navigation.profile() : employee(employees, existing.organizerId()));
        }
        TextField start = new TextField(existing == null ? "" : existing.startTime().toString());
        TextField end = new TextField(existing == null ? "" : existing.endTime().toString());
        start.setPromptText("HH:mm");
        end.setPromptText("HH:mm");
        TextField budget = new TextField(existing == null || existing.budget() == null ? "" : existing.budget().toPlainString());
        SchemaValidation.limitText(name, 100);
        SchemaValidation.restrictMoney(budget);
        if (existing != null && !existing.isPlanning()) {
            venue.setDisable(true);
            venue.setTooltip(new javafx.scene.control.Tooltip("Venue and agreed price are locked after Planning."));
        }
        if (organizerEdit) {
            client.setDisable(true);
            organizer.setDisable(true);
            status.setDisable(true);
            budget.setDisable(true);
            if (!existing.isPlanning() || existing.date().isBefore(org.example.event.dao.EventDAO.today())) {
                name.setDisable(true);
                date.setDisable(true);
                venue.setDisable(true);
                start.setDisable(true);
                end.setDisable(true);
            }
        }
        name.setId("editEventName");
        venue.setId("editEventVenue");
        budget.setId("editEventBudget");
        status.setId("editEventStatus");
        organizer.setId("editEventOrganizer");
        Label error = new Label();
        error.setWrapText(true);
        error.getStyleClass().add("client-form-error");

        GridPane form = ManagementDialogs.fields();
        form.getStyleClass().add("client-edit-form");
        addFields(form, List.of(ManagementDialogs.value(id == null ? "Generated on save" : Event.formatId(id)), name, client, date, venue, status, budget));
        form.addRow(7, new Label("Organizer"), organizer);
        form.addRow(8, new Label("Start time"), start);
        form.addRow(9, new Label("End time"), end);
        form.add(error, 0, 10, 2, 1);
        dialog.getDialogPane().setContent(form);
        ManagementDialogs.saveAsync(dialog, save, error, scene, navigation, () -> {
            if (client.getValue() == null || date.getValue() == null || status.getValue() == null
                    || venue.getValue() == null || organizer.getValue() == null) {
                throw new IllegalArgumentException("Choose a client, date, venue, organizer, and status.");
            }
            Event draft = new Event(id, name.getText(), date.getValue(), status.getValue(), client.getValue().key(),
                    venue.getValue().venueId(), organizer.getValue().key(), SchemaValidation.money(budget.getText()),
                    organizerEdit || existing != null && existing.venueId() == venue.getValue().venueId()
                            ? existing.agreedVenueCost() : venue.getValue().rentalCost(),
                    existing == null ? BigDecimal.ZERO : existing.clientPaidAmount(),
                    SchemaValidation.time(start.getText()), SchemaValidation.time(end.getText()));
            var actor = navigation.currentUser();
            return () -> existing == null ? dao.create(actor, draft)
                    : organizerEdit ? dao.updateOrganizerEvent(actor, existing, draft) : dao.updateManagerEvent(actor, existing, draft);
        });
        if (organizerEdit && (!existing.isPlanning() || existing.date().isBefore(org.example.event.dao.EventDAO.today()))) {
            // The DAO rejects these updates, so do not offer a Save that can only fail.
            dialog.getDialogPane().lookupButton(save).setDisable(true);
        }
        return dialog.showAndWait();
    }

    public static void showDetails(Window owner, EventDAO.Details persisted, boolean showAccounting) {
        var row = persisted.row();
        var event = row.event();
        Dialog<ButtonType> dialog = ManagementDialogs.open(owner, "Event Details", ButtonType.CLOSE);
        GridPane details = ManagementDialogs.fields();
        Label status = new Label();
        StatusBadgeCell.styleBadge(status, event.status());
        addFields(details, List.of(ManagementDialogs.value(event.id()), ManagementDialogs.value(event.name()),
                ManagementDialogs.value(row.client()), ManagementDialogs.value(DATE.format(event.date())),
                ManagementDialogs.value(row.venue()), status, ManagementDialogs.value(budgetText(event.budget()))));
        details.addRow(7, new Label("Event times"), ManagementDialogs.value(event.startTime() + " – " + event.endTime()));
        details.addRow(8, new Label("Organizer"), ManagementDialogs.value(row.organizer()));
        var bookings = persisted.bookings();
        details.addRow(9, new Label("Planning status"), ManagementDialogs.value(bookings.isEmpty() ? "No bookings yet" : "Bookings recorded"));
        String schedule = bookings.stream().map(item -> item.vendor() + " · " + item.time() + " · " + budgetText(item.cost()))
                .collect(java.util.stream.Collectors.joining("\n"));
        details.addRow(10, new Label("Scheduled vendors"), ManagementDialogs.value(schedule.isEmpty() ? "None" : schedule));
        var total = bookings.stream().map(EventDAO.Booking::cost).reduce(BigDecimal.ZERO, BigDecimal::add);
        details.addRow(11, new Label("Vendor booking total"), ManagementDialogs.value(budgetText(total)));
        if (showAccounting) {
            details.addRow(12, new Label("Agreed venue cost"), ManagementDialogs.value(budgetText(event.agreedVenueCost())));
            details.addRow(13, new Label("Client paid"), ManagementDialogs.value(budgetText(event.clientPaidAmount())));
            details.addRow(14, new Label("Payment status"), ManagementDialogs.value(event.paymentStatus()));
        }
        dialog.getDialogPane().setContent(details);
        dialog.showAndWait();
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
