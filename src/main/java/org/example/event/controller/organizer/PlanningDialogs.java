package org.example.event.controller.organizer;

import javafx.scene.control.*;
import javafx.scene.Scene;
import org.example.event.dao.EventDAO;
import org.example.event.util.Navigation;
import javafx.util.StringConverter;
import org.example.event.model.Client;
import org.example.event.model.Event;
import org.example.event.model.Venue;
import org.example.event.util.SchemaValidation;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

final class PlanningDialogs {
    private PlanningDialogs() {}

    static Optional<Event> create(Scene scene, Navigation navigation, EventDAO dao, EventDAO.Choices choices) {
        var name = new TextField();
        SchemaValidation.limitText(name, 100);
        var client = new ComboBox<Client>();
        client.getItems().setAll(choices.clients());
        client.setConverter(new StringConverter<>() {
            @Override public String toString(Client value) { return value == null ? "" : value.name(); }
            @Override public Client fromString(String value) { throw new UnsupportedOperationException(); }
        });
        var date = new DatePicker(EventDAO.today());
        date.setEditable(false);
        var venue = new ComboBox<Venue>();
        venue.getItems().setAll(choices.venues());
        var start = new TextField();
        var end = new TextField();
        start.setPromptText("HH:mm");
        end.setPromptText("HH:mm");
        var actor = navigation.currentUser();
        return OrganizerDialogs.editAsync(scene, "New Planning Event",
                List.of("Event Name", "Client", "Date", "Venue", "Organizer", "Start time", "End time"),
                List.of(name, client, date, venue, new Label(actor.fullName()), start, end), navigation, () -> {
                    if (name.getText().isBlank() || client.getValue() == null || date.getValue() == null || venue.getValue() == null) {
                        throw new IllegalArgumentException("Enter a name and select a client, current date, and venue.");
                    }
                    var draft = new Event(null, name.getText(), date.getValue(), "Planning",
                            client.getValue().key(), venue.getValue().venueId(), actor.employeeKey(),
                            BigDecimal.ZERO, venue.getValue().rentalCost(), BigDecimal.ZERO,
                            SchemaValidation.time(start.getText()), SchemaValidation.time(end.getText()));
                    return () -> dao.create(actor, draft);
                });
    }

    static Optional<Event> setup(Scene scene, Navigation navigation, EventDAO dao, Event event, List<Venue> venues) {
        var venue = new ComboBox<Venue>();
        venue.getItems().setAll(venues);
        venues.stream().filter(location -> location.venueId() == event.venueId()).findFirst().ifPresent(venue::setValue);
        var actor = navigation.currentUser();
        return OrganizerDialogs.editAsync(scene, "Event Setup", List.of("Venue"), List.of(venue), navigation, () -> {
            if (venue.getValue() == null) throw new IllegalArgumentException("Choose a venue.");
            int selectedVenue = venue.getValue().venueId();
            return () -> dao.updatePlanningVenue(actor, event, selectedVenue);
        });
    }
}
