package org.example.event.dao;

import org.example.event.model.*;
import org.example.event.util.DatabaseConnection;
import org.example.event.util.SchemaValidation;
import org.postgresql.util.PSQLException;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;

public final class EventDAO {
    public record Row(Event event, String client, String venue, String organizer) {}
    public record Booking(String vendor, LocalTime time, BigDecimal cost) {}
    public record Details(Row row, List<Booking> bookings, EventCosts costs, BigDecimal expenses) {}
    public record Choices(List<Client> clients, List<Venue> venues, List<Employee> organizers) {}
    public record CalendarData(List<Row> events, List<String> titles, List<String> venues) {}

    static final String PROJECTION = """
            SELECT e.event_id,e.client_id,e.venue_id,e.organizer_id,e.title,e.event_date,
                   e.start_time,e.end_time,e.budget,e.agreed_venue_cost,e.client_paid_amount,e.status,
                   c.client_name,v.venue_name,u.first_name || ' ' || u.last_name AS organizer_name
            FROM aura_events.event e
            JOIN aura_events.client c ON c.client_id=e.client_id
            JOIN aura_events.venue v ON v.venue_id=e.venue_id
            JOIN aura_events."user" u ON u.user_id=e.organizer_id
            """;
    static final String ORDER = " ORDER BY e.event_date,e.start_time,e.event_id";
    private static final String DEPENDENCIES = """
            SELECT EXISTS(SELECT 1 FROM aura_events.ticket WHERE event_id=?)
                OR EXISTS(SELECT 1 FROM aura_events.event_speaker WHERE event_id=?)
                OR EXISTS(SELECT 1 FROM aura_events.event_dj WHERE event_id=?)
                OR EXISTS(SELECT 1 FROM aura_events.event_food WHERE event_id=?)
            """;
    private static final String BOOKING_DETAILS = """
            SELECT 1 AS kind,s.name AS vendor,es.session_time AS starts,es.agreed_fee AS cost
            FROM aura_events.event_speaker es JOIN aura_events.speaker s USING(speaker_id)
            WHERE es.event_id=?
            UNION ALL
            SELECT 2,d.full_name,ed.performance_start,ed.agreed_cost
            FROM aura_events.event_dj ed JOIN aura_events.dj d USING(dj_id)
            WHERE ed.event_id=?
            UNION ALL
            SELECT 3,f.menu_name,ef.serving_time,ef.servings_count*ef.agreed_unit_cost
            FROM aura_events.event_food ef JOIN aura_events.food f USING(food_id)
            WHERE ef.event_id=?
            ORDER BY kind,starts,vendor
            """;

    public static LocalDate today() {
        return LocalDate.now(ZoneId.of("Asia/Gaza"));
    }

    public List<Row> list(User actor) throws SQLException {
        try (var connection = readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.MANAGER, Role.ORGANIZER, Role.EMPLOYEE);
            try (var statement = connection.prepareStatement(PROJECTION + " WHERE " + visibility(actor) + ORDER)) {
                bindOwner(statement, actor, 1);
                return readRows(statement);
            }
        }
    }

    public CalendarData listCalendar(User actor, LocalDate from, LocalDate toExclusive) throws SQLException {
        try (var connection = readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.MANAGER);
            try (var statement = connection.prepareStatement(PROJECTION
                    + " WHERE e.event_date>=? AND e.event_date<?" + ORDER)) {
                statement.setObject(1, from);
                statement.setObject(2, toExclusive);
                return new CalendarData(readRows(statement),
                        strings(connection, "SELECT DISTINCT title FROM aura_events.event ORDER BY title"),
                        strings(connection, "SELECT DISTINCT venue_name FROM aura_events.venue ORDER BY venue_name"));
            }
        }
    }

    public Details findDetails(User actor, int eventId) throws SQLException {
        try (var connection = readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.MANAGER, Role.ORGANIZER, Role.EMPLOYEE);
            Row event;
            try (var statement = connection.prepareStatement(PROJECTION + " WHERE e.event_id=? AND " + visibility(actor))) {
                statement.setInt(1, eventId);
                bindOwner(statement, actor, 2);
                var rows = readRows(statement);
                if (rows.isEmpty()) throw new IllegalArgumentException("This event is no longer available.");
                event = rows.getFirst();
            }
            try (var statement = connection.prepareStatement(BOOKING_DETAILS)) {
                for (int index = 1; index <= 3; index++) statement.setInt(index, eventId);
                try (var rows = statement.executeQuery()) {
                    var bookings = new ArrayList<Booking>();
                    while (rows.next()) {
                        bookings.add(new Booking(rows.getString("vendor"), rows.getObject("starts", LocalTime.class),
                                rows.getBigDecimal("cost")));
                    }
                    try (var costsQuery = connection.prepareStatement("""
                            SELECT e.client_paid_amount,e.agreed_venue_cost,
                              COALESCE((SELECT SUM(agreed_fee) FROM aura_events.event_speaker WHERE event_id=e.event_id),0) speakers,
                              COALESCE((SELECT SUM(agreed_cost) FROM aura_events.event_dj WHERE event_id=e.event_id),0) djs,
                              COALESCE((SELECT SUM(servings_count*agreed_unit_cost) FROM aura_events.event_food WHERE event_id=e.event_id),0) food,
                              f.total_expenses
                            FROM aura_events.event e JOIN aura_events.vw_event_financial_summary f USING(event_id)
                            WHERE e.event_id=?
                            """)) {
                        costsQuery.setInt(1,eventId);
                        try (var costs = costsQuery.executeQuery()) {
                            if (!costs.next()) throw stale();
                            return new Details(event, bookings, new EventCosts(costs.getBigDecimal("client_paid_amount"),
                                    costs.getBigDecimal("agreed_venue_cost"), costs.getBigDecimal("speakers"),
                                    costs.getBigDecimal("djs"), costs.getBigDecimal("food")), costs.getBigDecimal("total_expenses"));
                        }
                    }
                }
            }
        }
    }

    public Choices formChoices(User actor) throws SQLException {
        try (var connection = readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.MANAGER, Role.ORGANIZER);
            var clients = new ArrayList<Client>();
            try (var statement = connection.prepareStatement("""
                    SELECT client_id,client_name,phone,email,address,contact_person
                    FROM aura_events.client ORDER BY client_name,client_id
                    """); var rows = statement.executeQuery()) {
                while (rows.next()) clients.add(new Client(rows.getInt(1), rows.getString(2), rows.getString(3),
                        rows.getString(4), rows.getString(5), rows.getString(6)));
            }
            var venues = new ArrayList<Venue>();
            try (var statement = connection.prepareStatement("""
                    SELECT venue_id,venue_name,city,address,capacity,rental_cost
                    FROM aura_events.venue ORDER BY venue_name,venue_id
                    """); var rows = statement.executeQuery()) {
                while (rows.next()) venues.add(new Venue(rows.getInt(1), rows.getString(2), rows.getString(3),
                        rows.getString(4), rows.getInt(5), rows.getBigDecimal(6)));
            }
            var organizers = new ArrayList<Employee>();
            if (actor.role() == Role.MANAGER) {
                try (var statement = connection.prepareStatement("""
                        SELECT user_id,first_name,last_name,email,phone,hire_date
                        FROM aura_events."user" WHERE role='Organizer' AND is_active
                        ORDER BY first_name,last_name,user_id
                        """); var rows = statement.executeQuery()) {
                    while (rows.next()) organizers.add(new Employee(rows.getInt(1), rows.getString(2), rows.getString(3),
                            rows.getString(4), rows.getString(5), Role.ORGANIZER, rows.getObject(6, LocalDate.class), true, null));
                }
            }
            return new Choices(clients, venues, organizers);
        }
    }

    public Event create(User actor, Event draft) throws SQLException {
        return write(actor, connection -> {
            validateSchedule(draft);
            if (draft.date().isBefore(today())) throw new IllegalArgumentException("A new event cannot be scheduled before today.");
            if (!draft.isPlanning() || draft.clientPaidAmount().signum() != 0) {
                throw new IllegalArgumentException("New events must start in Planning without a recorded payment.");
            }
            Integer owner = draft.organizerId();
            BigDecimal budget = draft.budget();
            if (actor.role() == Role.ORGANIZER) {
                if (!actor.employeeKey().equals(owner) || budget.signum() != 0) {
                    throw new IllegalArgumentException("Organizer events must belong to the signed-in Organizer and start with a zero budget.");
                }
            }
            checkOrganizer(connection, owner);
            BigDecimal venueCost = readVenuePrice(connection, draft.venueId());
            int generated;
            try (var statement = connection.prepareStatement("""
                    INSERT INTO aura_events.event(client_id,venue_id,organizer_id,title,event_date,start_time,end_time,budget,agreed_venue_cost)
                    VALUES (?,?,?,?,?,?,?,?,?) RETURNING event_id
                    """)) {
                bindFields(statement, draft, venueCost);
                try (var rows = statement.executeQuery()) {
                    if (!rows.next()) throw new SQLException("No event ID was generated.");
                    generated = rows.getInt(1);
                }
            }
            return currentEvent(connection, generated);
        }, Role.MANAGER, Role.ORGANIZER);
    }

    public Event updateManagerEvent(User actor, Event original, Event draft) throws SQLException {
        return write(actor, connection -> {
            Event current = lockCurrent(connection, original);
            if (!current.key().equals(draft.key())) throw new IllegalArgumentException("Select the original event.");
            validateSchedule(draft);
            if (!Event.allowedStatuses(current.status()).contains(draft.status())) {
                throw new IllegalArgumentException("Cannot change an event from " + current.status() + " to " + draft.status() + ".");
            }
            if (current.clientPaidAmount().compareTo(draft.budget()) > 0) {
                throw new IllegalArgumentException("Budget cannot be below the amount already paid.");
            }
            BigDecimal venueCost = current.agreedVenueCost();
            if (current.venueId() != draft.venueId()) {
                if (!current.isPlanning()) throw new IllegalArgumentException("Venue and agreed prices are locked after Planning.");
                venueCost = readVenuePrice(connection, draft.venueId());
            }
            checkOrganizer(connection, draft.organizerId());
            try (var statement = connection.prepareStatement("""
                    UPDATE aura_events.event SET client_id=?,venue_id=?,organizer_id=?,title=?,event_date=?,
                        start_time=?,end_time=?,budget=?,agreed_venue_cost=?,status=? WHERE event_id=?
                    """)) {
                bindFields(statement, draft, venueCost);
                statement.setString(10, draft.status());
                statement.setInt(11, current.key());
                requireOne(statement);
            }
            return currentEvent(connection, current.key());
        }, Role.MANAGER);
    }

    public Event assignOrganizer(User actor, Event original, int organizerId) throws SQLException {
        return write(actor, connection -> {
            Event current = lockCurrent(connection, original);
            checkOrganizer(connection, organizerId);
            try (var statement = connection.prepareStatement("UPDATE aura_events.event SET organizer_id=? WHERE event_id=?")) {
                statement.setInt(1, organizerId);
                statement.setInt(2, current.key());
                requireOne(statement);
            }
            return current.withOrganizer(organizerId);
        }, Role.MANAGER);
    }

    public Event updateOrganizerEvent(User actor, Event original, Event draft) throws SQLException {
        return write(actor, connection -> {
            Event current = ownedEvent(connection, actor, original.key(), true);
            if (!current.equals(original)) throw stale();
            if (!current.key().equals(draft.key()) || !current.clientKey().equals(draft.clientKey())
                    || !current.organizerId().equals(draft.organizerId()) || !current.status().equals(draft.status())
                    || current.budget().compareTo(draft.budget()) != 0
                    || current.clientPaidAmount().compareTo(draft.clientPaidAmount()) != 0
                    || current.agreedVenueCost().compareTo(draft.agreedVenueCost()) != 0) {
                throw new IllegalArgumentException("Organizer edits cannot change ownership, client, status, budget, payments, or agreed prices.");
            }
            validateSchedule(draft);
            if (draft.date().isBefore(today())) throw new IllegalArgumentException("Choose a current or future event date.");
            BigDecimal agreedCost = current.venueId() == draft.venueId() ? current.agreedVenueCost()
                    : readVenuePrice(connection, draft.venueId());
            try (var capacity = connection.prepareStatement("""
                    SELECT capacity >= (SELECT count(*) FROM aura_events.ticket WHERE event_id=?)
                    FROM aura_events.venue WHERE venue_id=? FOR NO KEY UPDATE
                    """)) {
                capacity.setInt(1,current.key());
                capacity.setInt(2,draft.venueId());
                try (var rows = capacity.executeQuery()) {
                    if (!rows.next() || !rows.getBoolean(1))
                        throw new IllegalArgumentException("This venue cannot accommodate all sold tickets.");
                }
            }
            try (var statement = connection.prepareStatement("""
                    UPDATE aura_events.event SET title=?,event_date=?,start_time=?,end_time=?,venue_id=?,agreed_venue_cost=?
                    WHERE event_id=?
                    """)) {
                statement.setString(1,SchemaValidation.required(draft.name(),"Event title"));
                statement.setObject(2,draft.date());
                statement.setObject(3,draft.startTime());
                statement.setObject(4,draft.endTime());
                statement.setInt(5,draft.venueId());
                statement.setBigDecimal(6,agreedCost);
                statement.setInt(7,current.key());
                requireOne(statement);
            }
            return currentEvent(connection,current.key());
        },Role.ORGANIZER);
    }

    public Event updatePlanningVenue(User actor, Event original, int venueId) throws SQLException {
        return write(actor, connection -> {
            Event current = ownedEvent(connection, actor, original.key(), true);
            if (!current.equals(original)) throw stale();
            BigDecimal agreedCost = current.agreedVenueCost();
            if (venueId != current.venueId()) agreedCost = readVenuePrice(connection, venueId);
            try (var capacity = connection.prepareStatement("""
                    SELECT capacity >= (SELECT count(*) FROM aura_events.ticket WHERE event_id=?)
                    FROM aura_events.venue WHERE venue_id=? FOR NO KEY UPDATE
                    """)) {
                capacity.setInt(1, current.key());
                capacity.setInt(2, venueId);
                try (var rows = capacity.executeQuery()) {
                    if (!rows.next()) throw new IllegalArgumentException("Select a current venue.");
                    if (!rows.getBoolean(1)) throw new IllegalArgumentException("This venue cannot accommodate all sold tickets.");
                }
            }
            try (var statement = connection.prepareStatement("""
                    UPDATE aura_events.event SET venue_id=?,agreed_venue_cost=? WHERE event_id=?
                    """)) {
                statement.setInt(1, venueId);
                statement.setBigDecimal(2, agreedCost);
                statement.setInt(3, current.key());
                requireOne(statement);
            }
            return currentEvent(connection, current.key());
        }, Role.ORGANIZER);
    }

    static Event ownedEvent(Connection connection, User actor, int eventId, boolean forWrite) throws SQLException {
        String sql = PROJECTION + " WHERE e.event_id=? AND e.organizer_id=?"
                + (forWrite ? " FOR NO KEY UPDATE OF e" : "");
        try (var statement = connection.prepareStatement(sql)) {
            statement.setInt(1, eventId);
            statement.setInt(2, actor.employeeKey());
            var rows = readRows(statement);
            if (rows.isEmpty()) throw new IllegalArgumentException("Select an event assigned to you.");
            Event event = rows.getFirst().event();
            if (forWrite && (!event.isPlanning() || event.date().isBefore(today()))) {
                throw new IllegalArgumentException("Choose an assigned, current Planning event. Venue and vendor bookings are locked after Planning.");
            }
            return event;
        }
    }

    public boolean checkDependencies(User actor, Event original) throws SQLException {
        try (var connection = readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.MANAGER);
            try (var statement = connection.prepareStatement(PROJECTION + " WHERE e.event_id=?")) {
                statement.setInt(1, original.key());
                var rows = readRows(statement);
                if (rows.isEmpty()) throw stale();
                return hasDependencies(connection, rows.getFirst().event());
            }
        }
    }

    public Event delete(User actor, Event original) throws SQLException {
        return write(actor, connection -> {
            Event current = lockCurrent(connection, original);
            if (hasDependencies(connection, current)) throw new IllegalArgumentException(deletionMessage(current));
            try (var statement = connection.prepareStatement("DELETE FROM aura_events.event WHERE event_id=?")) {
                statement.setInt(1, current.key());
                requireOne(statement);
            }
            return current;
        }, Role.MANAGER);
    }

    public static String deletionMessage(Event event) {
        String message = "This event has tickets, vendor bookings, or recorded payments.";
        return event.isPlanning() || "Confirmed".equals(event.status())
                ? message + " You can cancel the event instead." : message;
    }

    private static boolean hasDependencies(Connection connection, Event event) throws SQLException {
        if (event.clientPaidAmount().signum() > 0) return true;
        try (var statement = connection.prepareStatement(DEPENDENCIES)) {
            for (int index = 1; index <= 4; index++) statement.setInt(index, event.key());
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new SQLException("Could not check event dependencies.");
                return rows.getBoolean(1);
            }
        }
    }

    private static Event lockCurrent(Connection connection, Event original) throws SQLException {
        Event current = currentEvent(connection, original.key());
        if (!current.equals(original)) throw stale();
        return current;
    }

    private static Event currentEvent(Connection connection, int eventId) throws SQLException {
        try (var statement = connection.prepareStatement(PROJECTION + " WHERE e.event_id=? FOR UPDATE OF e")) {
            statement.setInt(1, eventId);
            var rows = readRows(statement);
            if (rows.isEmpty()) throw stale();
            return rows.getFirst().event();
        }
    }

    private static IllegalArgumentException stale() {
        return new IllegalArgumentException("This event changed or no longer exists. Reopen the page and try again.");
    }

    private static void checkOrganizer(Connection connection, Integer organizerId) throws SQLException {
        if (organizerId == null) throw new IllegalArgumentException("Select an active organizer.");
        try (var statement = connection.prepareStatement("""
                SELECT user_id FROM aura_events."user" WHERE user_id=? AND role='Organizer' AND is_active FOR SHARE
                """)) {
            statement.setInt(1, organizerId);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Select an active organizer.");
            }
        }
    }

    private static BigDecimal readVenuePrice(Connection connection, int venueId) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT rental_cost FROM aura_events.venue WHERE venue_id=? FOR NO KEY UPDATE")) {
            statement.setInt(1, venueId);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Select a current venue.");
                return rows.getBigDecimal(1);
            }
        }
    }

    private static void validateSchedule(Event draft) {
        if (draft.date() == null || draft.clientKey() == null || draft.venueId() <= 0) {
            throw new IllegalArgumentException("Choose a client, date, and venue.");
        }
        SchemaValidation.timeRange(draft.startTime(), draft.endTime());
    }

    private static void bindFields(PreparedStatement statement, Event event, BigDecimal venueCost) throws SQLException {
        statement.setInt(1, event.clientKey());
        statement.setInt(2, event.venueId());
        statement.setInt(3, event.organizerId());
        statement.setString(4, event.name());
        statement.setObject(5, event.date());
        statement.setObject(6, event.startTime());
        statement.setObject(7, event.endTime());
        statement.setBigDecimal(8, event.budget());
        statement.setBigDecimal(9, venueCost);
    }

    private static String visibility(User actor) {
        return switch (actor.role()) {
            case ORGANIZER -> "e.organizer_id=?";
            case MANAGER, EMPLOYEE -> "TRUE";
            case ACCOUNTANT -> throw new IllegalArgumentException("Your role does not allow this operation.");
        };
    }

    private static void bindOwner(PreparedStatement statement, User actor, int position) throws SQLException {
        if (actor.role() == Role.ORGANIZER) statement.setInt(position, actor.employeeKey());
    }

    static List<Row> readRows(PreparedStatement statement) throws SQLException {
        try (var rows = statement.executeQuery()) {
            var result = new ArrayList<Row>();
            while (rows.next()) {
                var event = new Event(rows.getInt("event_id"), rows.getString("title"), rows.getObject("event_date", LocalDate.class),
                        rows.getString("status"), rows.getInt("client_id"), rows.getInt("venue_id"), rows.getInt("organizer_id"),
                        rows.getBigDecimal("budget"), rows.getBigDecimal("agreed_venue_cost"), rows.getBigDecimal("client_paid_amount"),
                        rows.getObject("start_time", LocalTime.class), rows.getObject("end_time", LocalTime.class));
                result.add(new Row(event, rows.getString("client_name"), rows.getString("venue_name"), rows.getString("organizer_name")));
            }
            return result;
        }
    }

    private static List<String> strings(Connection connection, String sql) throws SQLException {
        try (var statement = connection.prepareStatement(sql); var rows = statement.executeQuery()) {
            var result = new ArrayList<String>();
            while (rows.next()) result.add(rows.getString(1));
            return result;
        }
    }

    private static void requireOne(PreparedStatement statement) throws SQLException {
        if (statement.executeUpdate() != 1) throw stale();
    }

    static Connection readConnection() throws SQLException {
        Connection connection = DatabaseConnection.open();
        try {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            return connection;
        } catch (SQLException failure) {
            try { connection.close(); } catch (SQLException closeFailure) { failure.addSuppressed(closeFailure); }
            throw failure;
        }
    }

    @FunctionalInterface
    private interface EventWrite { Event run(Connection connection) throws SQLException; }

    private static Event write(User actor, EventWrite operation, Role... roles) throws SQLException {
        try (var connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                UserDAO.verifyCurrent(connection, actor, roles);
                Event result = operation.run(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                if (failure instanceof PSQLException postgres && postgres.getServerErrorMessage() != null) {
                    var error = postgres.getServerErrorMessage();
                    if ("event_venue_date_uq".equals(error.getConstraint())) {
                        throw new IllegalArgumentException("This venue already has an event on that date, including cancelled events.");
                    }
                    if ("23503".equals(postgres.getSQLState())) {
                        throw new IllegalArgumentException("An event reference changed or related records prevent the operation.");
                    }
                    String message = error.getMessage();
                    if ("P0001".equals(postgres.getSQLState()) && message != null && (
                            message.startsWith("This event has tickets") || message.startsWith("The schedule cannot change")
                            || message.startsWith("This venue cannot accommodate") || message.startsWith("Select an active organizer")
                            || message.startsWith("A new event cannot be scheduled"))) {
                        throw new IllegalArgumentException(message);
                    }
                }
                throw failure;
            }
        }
    }
}
