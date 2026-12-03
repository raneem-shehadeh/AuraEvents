package org.example.event.controller.organizer;

import javafx.scene.control.*;
import javafx.stage.Window;
import javafx.util.StringConverter;
import org.example.event.model.Client;
import org.example.event.model.Event;
import org.example.event.model.Venue;
import org.example.event.util.ApplicationData;
import org.example.event.util.SchemaValidation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

final class PlanningDialogs {
    private PlanningDialogs() {}

    static Optional<Event> create(Window owner, ApplicationData data, Integer organizer) {
        var name = new TextField();
        var client = new ComboBox<Client>();
        client.getItems().setAll(data.clients);
        client.setConverter(new StringConverter<>() {
            @Override public String toString(Client value) { return value == null ? "" : value.name(); }
            @Override public Client fromString(String value) { throw new UnsupportedOperationException(); }
        });
        var date = new DatePicker(LocalDate.now());
        date.setEditable(false);
        var venue = new ComboBox<Venue>();
        venue.getItems().setAll(data.venues);
        var start = new TextField();
        var end = new TextField();
        start.setPromptText("HH:mm");
        end.setPromptText("HH:mm");
        String assigned = data.staff(organizer).fullName();
        return OrganizerDialogs.edit(owner, "New Planning Event", List.of("Event Name", "Client", "Date", "Venue", "Organizer", "Start time", "End time"),
                List.of(name, client, date, venue, new Label(assigned), start, end), () -> {
                    if (name.getText().isBlank() || client.getValue() == null
                            || date.getValue() == null || date.getValue().isBefore(LocalDate.now()) || venue.getValue() == null) {
                        throw new IllegalArgumentException("Enter a name and select a client, current date, and venue.");
                    }
                    int id = org.example.event.util.DemoIds.next();
                    var draft = new Event(id, name.getText().strip(), date.getValue(), "Planning",
                            client.getValue().key(), venue.getValue().venueId(), organizer,
                            BigDecimal.ZERO, venue.getValue().rentalCost(), BigDecimal.ZERO,
                            SchemaValidation.time(start.getText()), SchemaValidation.time(end.getText()));
                    data.planning.create(organizer, draft, venue.getValue());
                    return draft;
                });
    }

    static Optional<Boolean> setup(Window owner, ApplicationData data, Integer organizer, Event event) {
        var venue = new ComboBox<Venue>();
        venue.getItems().setAll(data.venues);
        data.venues.stream().filter(location -> location.venueId() == event.venueId()).findFirst()
                .ifPresent(venue::setValue);
        return OrganizerDialogs.edit(owner, "Event Setup", List.of("Venue"), List.of(venue), () -> {
            data.planning.saveSetup(organizer, event, venue.getValue());
            return true;
        });
    }
}
