package org.example.event.util;

import org.example.event.model.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.function.Function;
import java.util.function.ToIntFunction;

public final class EventPlanning {

    private final ApplicationData data;
    private final List<EventSpeaker> speakers = new ArrayList<>();
    private final List<EventDJ> djs = new ArrayList<>();
    private final List<EventFood> foods = new ArrayList<>();

    EventPlanning(ApplicationData data) {
        this.data = data;
    }

    public void assign(Event event, Employee organizer) {
        data.requireRole(Role.MANAGER);
        if (organizer == null || !data.employees.contains(organizer)
                || organizer.accountRole() != Role.ORGANIZER || !organizer.isActive()) {
            throw new IllegalArgumentException("Select an active organizer.");
        }
        ApplicationData.saveRecord(data.eventsStore, event, event.withOrganizer(organizer.key()), Event::key);
    }

    public Integer organizerKey(Event event) { return event.organizerId(); }

    public List<Event> assigned(Integer organizer) {
        return data.events.stream().filter(event -> organizer.equals(organizerKey(event)))
                .sorted(Comparator.comparing(Event::date).thenComparing(Event::name)).toList();
    }

    public String progress(Event event) {
        return hasBookings(event) ? "Bookings recorded" : "No bookings yet";
    }

    public boolean hasBookings(Event event) {
        return !speakers(event).isEmpty() || !djs(event).isEmpty() || !foods(event).isEmpty();
    }

    public List<EventSpeaker> speakers(Event event) { return forEvent(speakers, EventSpeaker::eventKey, event); }
    public List<EventDJ> djs(Event event) { return forEvent(djs, EventDJ::eventKey, event); }
    public List<EventFood> foods(Event event) { return forEvent(foods, EventFood::eventKey, event); }

    private <T> List<T> forEvent(List<T> rows, Function<T, Integer> key, Event event) {
        return rows.stream().filter(row -> event.key().equals(key.apply(row))).toList();
    }

    public Speaker speaker(int id) { return data.speakers.stream().filter(row -> row.speakerId() == id).findFirst().orElseThrow(); }
    public DJ dj(int id) { return data.djs.stream().filter(row -> row.djId() == id).findFirst().orElseThrow(); }
    public Food food(int id) { return data.foods.stream().filter(row -> row.foodId() == id).findFirst().orElseThrow(); }

    public String venueName(Event event) {
        var venue = data.venueFor(event);
        return venue == null ? "" : venue.name();
    }

    public void saveSetup(Integer organizer, Event event, Venue venue) {
        requireEditable(organizer, event);
        validateVenue(event, venue);
        ApplicationData.saveRecord(data.eventsStore, event, event.withVenue(venue), Event::key);
    }

    public void create(Integer organizer, Event draft, Venue venue) {
        Employee account = data.requireActor(organizer, Role.ORGANIZER);
        if (!organizer.equals(draft.organizerId()) || !"Planning".equals(draft.status())) {
            throw new IllegalArgumentException("Organizer events must belong to the signed-in Organizer and start in Planning.");
        }
        validateEvent(draft, venue, account);
        if (draft.clientPaidAmount().signum() != 0) {
            throw new IllegalArgumentException("Client payments must be recorded by an Accountant.");
        }
        ApplicationData.saveRecord(data.eventsStore, null, draft, Event::key);
    }

    public void validateEvent(Event event, Venue venue, Employee organizer) {
        if (organizer == null || !data.employees.contains(organizer) || organizer.accountRole() != Role.ORGANIZER
                || !organizer.isActive()) throw new IllegalArgumentException("Select an active organizer.");
        if (event.clientKey() == null || data.clients.stream().noneMatch(client -> client.key().equals(event.clientKey()))) {
            throw new IllegalArgumentException("Choose a client.");
        }
        SchemaValidation.required(event.name(), "an event title");
        if (event.date() == null || !Event.STATUSES.contains(event.status())) throw new IllegalArgumentException("Choose a date and status.");
        SchemaValidation.money(event.budget());
        SchemaValidation.money(event.agreedVenueCost());
        SchemaValidation.money(event.clientPaidAmount());
        if (!organizer.key().equals(event.organizerId()) || venue == null || event.venueId() != venue.venueId()) {
            throw new IllegalArgumentException("Choose a venue and organizer for the event.");
        }
        SchemaValidation.timeRange(event.startTime(), event.endTime());
        validateVenue(event, venue);
    }

    private void recordManagerSetup(Event event, Event old, Venue venue, Employee organizer) {
        data.requireRole(Role.MANAGER);
        BigDecimal priorPayment = old == null ? BigDecimal.ZERO : old.clientPaidAmount();
        if (priorPayment.compareTo(event.clientPaidAmount()) != 0) {
            throw new IllegalArgumentException("Client payments must be recorded by an Accountant.");
        }
        validateEvent(event, venue, organizer);
        if (old != null && hasDependencies(old)
                && (!old.date().equals(event.date()) || !old.startTime().equals(event.startTime())
                || !old.endTime().equals(event.endTime()))) {
            throw new IllegalArgumentException("The schedule cannot change while the event has tickets or vendor bookings.");
        }
    }

    public void saveManagerEvent(Event event, Event previous, Venue venue, Employee organizer) {
        recordManagerSetup(event, previous, venue, organizer);
        ApplicationData.saveRecord(data.eventsStore, previous, event, Event::key);
    }

    public void deleteEvent(Event event) {
        data.requireRole(Role.MANAGER);
        if (hasDependencies(event)) throw new IllegalArgumentException("This event has tickets or vendor bookings.");
        if (!data.eventsStore.remove(event)) throw new IllegalArgumentException("Select a current event.");
    }

    void seedSpeakerBooking(EventSpeaker booking) {
        speakers.add(booking);
    }

    private void validateVenue(Event event, Venue venue) {
        if (venue == null || !data.venues.contains(venue)) throw new IllegalArgumentException("Choose a venue from the catalog.");
        long sold = data.tickets.stream().filter(ticket -> event.key().equals(ticket.eventKey())).count();
        if (sold > venue.capacity()) throw new IllegalArgumentException("This venue cannot accommodate all sold tickets.");
        if (data.events.stream().anyMatch(other -> !other.key().equals(event.key()) && other.date().equals(event.date())
                && venue.venueId() == other.venueId())) {
            throw new IllegalArgumentException("This venue already has an event on that date, including cancelled events.");
        }
    }

    public void saveBooking(Integer organizer, Event event, EventSpeaker old, EventSpeaker row) {
        requireBooking(organizer, event, row.eventKey());
        speaker(row.speakerId());
        save(event, speakers, old, row, EventSpeaker::eventKey, EventSpeaker::speakerId, EventSpeaker::sessionTime, ignored -> null, true);
    }

    public void saveBooking(Integer organizer, Event event, EventDJ old, EventDJ row) {
        requireBooking(organizer, event, row.eventKey());
        dj(row.djId());
        save(event, djs, old, row, EventDJ::eventKey, EventDJ::djId, EventDJ::performanceStart, EventDJ::performanceEnd, false);
    }

    public void saveBooking(Integer organizer, Event event, EventFood old, EventFood row) {
        requireBooking(organizer, event, row.eventKey());
        food(row.foodId());
        save(event, foods, old, row, EventFood::eventKey, EventFood::foodId, EventFood::servingTime, ignored -> null, true);
    }

    private <T> void save(Event event, List<T> rows, T old, T row, Function<T, Integer> eventKey,
                          ToIntFunction<T> providerId, Function<T, LocalTime> start, Function<T, LocalTime> end, boolean timedKey) {
        LocalTime begins = start.apply(row);
        LocalTime finishes = end.apply(row);
        if (begins.isBefore(event.startTime()) || !begins.isBefore(event.endTime())
                || (finishes != null && finishes.isAfter(event.endTime()))) {
            throw new IllegalArgumentException("The booking must fit within the event schedule.");
        }
        int oldIndex = old == null ? -1 : rows.indexOf(old);
        if (old != null && (oldIndex < 0 || !event.key().equals(eventKey.apply(old)))) {
            throw new IllegalArgumentException("Select a current booking.");
        }
        for (int i = 0; i < rows.size(); i++) {
            T existing = rows.get(i);
            if (i == oldIndex || providerId.applyAsInt(existing) != providerId.applyAsInt(row)) continue;
            Integer key = eventKey.apply(existing);
            if (event.key().equals(key) && (!timedKey || start.apply(existing).equals(start.apply(row)))) {
                throw new IllegalArgumentException("This booking already exists for the selected event.");
            }
            boolean activeSameDate = data.events.stream().anyMatch(other -> other.key().equals(key)
                    && other.date().equals(event.date()) && !"Cancelled".equals(other.status()));
            if (activeSameDate && overlaps(start.apply(existing), end.apply(existing), start.apply(row), end.apply(row))) {
                throw new IllegalArgumentException("This vendor has a conflicting booking at that time.");
            }
        }
        if (oldIndex < 0) rows.add(row);
        else rows.set(oldIndex, row);
    }

    public void removeBooking(Integer organizer, Event event, EventSpeaker row) {
        requireBooking(organizer, event, row.eventKey());
        speakers.remove(row);
    }

    public void removeBooking(Integer organizer, Event event, EventDJ row) {
        requireBooking(organizer, event, row.eventKey());
        djs.remove(row);
    }

    public void removeBooking(Integer organizer, Event event, EventFood row) {
        requireBooking(organizer, event, row.eventKey());
        foods.remove(row);
    }

    public boolean hasDependencies(Event event) {
        return hasBookings(event) || data.tickets.stream().anyMatch(ticket -> event.key().equals(ticket.eventKey()));
    }

    public boolean preventsRoleChange(Employee employee) {
        return data.events.stream().anyMatch(event -> employee.key().equals(event.organizerId()))
                || data.tickets.stream().anyMatch(ticket -> employee.key().equals(ticket.seller()));
    }

    private void requireBooking(Integer organizer, Event event, Integer key) {
        requireEditable(organizer, event);
        if (!event.key().equals(key)) throw new IllegalArgumentException("The booking belongs to a different event.");
    }

    private void requireEditable(Integer organizer, Event event) {
        data.requireActor(organizer, Role.ORGANIZER);
        if (event == null || !data.events.contains(event) || !organizer.equals(organizerKey(event))
                || event.status().equals("Completed") || event.status().equals("Cancelled") || event.date().isBefore(LocalDate.now())) {
            throw new IllegalArgumentException("Choose an assigned, current event that is open for planning.");
        }
    }

    private static boolean overlaps(LocalTime start, LocalTime end, LocalTime otherStart, LocalTime otherEnd) {
        if (end == null && otherEnd == null) return start.equals(otherStart);
        if (end == null) return !start.isBefore(otherStart) && start.isBefore(otherEnd);
        if (otherEnd == null) return overlaps(otherStart, otherEnd, start, end);
        return start.isBefore(otherEnd) && otherStart.isBefore(end);
    }

    public static BigDecimal suggestedDjCost(BigDecimal hourlyRate, LocalTime start, LocalTime end) {
        SchemaValidation.timeRange(start, end);
        return hourlyRate.multiply(BigDecimal.valueOf(Duration.between(start, end).toSeconds()))
                .divide(BigDecimal.valueOf(3600), 2, RoundingMode.HALF_UP);
    }

    public BigDecimal vendorTotal(Event event) {
        EventCosts totals = costs(event);
        return totals.speaker().add(totals.dj()).add(totals.food());
    }

    public List<String> bookingDetails(Event event) {
        List<String> details = new ArrayList<>();
        speakers(event).forEach(row -> details.add(speaker(row.speakerId()).name() + " · " + row.sessionTime() + " · " + Money.format(row.agreedFee())));
        djs(event).forEach(row -> details.add(dj(row.djId()).fullName() + " · " + row.performanceStart() + " · " + Money.format(row.agreedCost())));
        foods(event).forEach(row -> details.add(food(row.foodId()).menuName() + " · " + row.servingTime() + " · " + Money.format(row.totalCost())));
        return details;
    }

    EventCosts costs(Event event) {
        return new EventCosts(event.clientPaidAmount(), event.agreedVenueCost(),
                total(speakers(event), EventSpeaker::agreedFee),
                total(djs(event), EventDJ::agreedCost),
                total(foods(event), EventFood::totalCost));
    }

    private static <T> BigDecimal total(List<T> rows, Function<T, BigDecimal> cost) {
        return rows.stream().map(cost).reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
