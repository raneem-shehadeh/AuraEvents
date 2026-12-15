package org.example.event.dao;

import org.example.event.model.EventFood;
import org.example.event.model.Event;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public final class EventFoodDAO {
    public List<EventFood> list(User actor, int eventId) throws SQLException {
        try (var connection = EventDAO.readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
            EventDAO.ownedEvent(connection, actor, eventId, false);
            try (var statement = connection.prepareStatement("""
                    SELECT event_id,food_id,serving_time,servings_count,agreed_unit_cost,special_notes
                    FROM aura_events.event_food WHERE event_id=? ORDER BY serving_time,food_id
                    """)) {
                statement.setInt(1, eventId);
                try (var rows = statement.executeQuery()) {
                    var result = new ArrayList<EventFood>();
                    while (rows.next()) result.add(read(rows));
                    return result;
                }
            }
        }
    }

    public void create(User actor, EventFood booking) throws SQLException {
        write(actor, null, booking);
    }

    public void update(User actor, EventFood original, EventFood draft) throws SQLException {
        if (!original.eventKey().equals(draft.eventKey())) {
            throw new IllegalArgumentException("A booking cannot move to another event.");
        }
        write(actor, original, draft);
    }

    public void remove(User actor, EventFood original) throws SQLException {
        write(actor, original, null);
    }

    private void write(User actor, EventFood original, EventFood draft) throws SQLException {
        EventFood target = original == null ? draft : original;
        BookingTransaction.run(actor, target.eventKey(), (connection, event) -> {
            lockVendors(connection, target.foodId(), draft == null ? target.foodId() : draft.foodId());
            if (original != null) checkOriginal(connection, original);
            if (draft != null) {
                BookingTransaction.requireSchedule(event, draft.servingTime(), null);
                checkConflict(connection, event, original, draft);
            }

            if (original == null) {
                try (var statement = connection.prepareStatement("""
                        INSERT INTO aura_events.event_food (event_id,food_id,serving_time,servings_count,agreed_unit_cost,special_notes)
                        VALUES (?,?,?,?,?,?)
                        """)) {
                    statement.setInt(1, draft.eventKey());
                    bindFields(statement, draft, 2);
                    BookingTransaction.requireOne(statement);
                }
            } else if (draft == null) {
                try (var statement = connection.prepareStatement("DELETE FROM aura_events.event_food WHERE event_id=? AND food_id=? AND serving_time=?")) {
                    bindKey(statement, original, 1);
                    BookingTransaction.requireOne(statement);
                }
            } else {
                try (var statement = connection.prepareStatement("""
                        UPDATE aura_events.event_food SET food_id=?,serving_time=?,servings_count=?,agreed_unit_cost=?,special_notes=?
                        WHERE event_id=? AND food_id=? AND serving_time=?
                        """)) {
                    bindFields(statement, draft, 1);
                    bindKey(statement, original, 6);
                    BookingTransaction.requireOne(statement);
                }
            }
        });
    }

    private static void lockVendors(Connection connection, int original, int proposed) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT food_id FROM aura_events.food
                WHERE food_id IN (?,?) ORDER BY food_id FOR NO KEY UPDATE
                """)) {
            statement.setInt(1, original);
            statement.setInt(2, proposed);
            try (var rows = statement.executeQuery()) {
                int count = 0;
                while (rows.next()) count++;
                if (count != (original == proposed ? 1 : 2)) throw new IllegalArgumentException("Select a current vendor.");
            }
        }
    }

    private static void checkOriginal(Connection connection, EventFood original) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT event_id,food_id,serving_time,servings_count,agreed_unit_cost,special_notes FROM aura_events.event_food WHERE event_id=? AND food_id=? AND serving_time=? FOR UPDATE
                """)) {
            bindKey(statement, original, 1);
            try (var rows = statement.executeQuery()) {
                if (!rows.next() || !read(rows).equals(original)) throw BookingTransaction.stale();
            }
        }
    }

    private static void checkConflict(Connection connection, Event event, EventFood original, EventFood draft)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT b.event_id FROM aura_events.event_food b JOIN aura_events.event e ON e.event_id=b.event_id
                WHERE b.food_id=? AND e.event_date=?
                  AND b.serving_time=? AND (e.status<>'Cancelled' OR b.event_id=?)
                  AND NOT (? AND b.event_id=? AND b.food_id=? AND b.serving_time=?)
                """)) {
            statement.setInt(1, draft.foodId());
            statement.setObject(2, event.date());
            statement.setObject(3, draft.servingTime());
            statement.setInt(4, event.key());
            statement.setBoolean(5, original != null);
            bindKey(statement, original == null ? draft : original, 6);
            try (var rows = statement.executeQuery()) {
                boolean conflict = false;
                while (rows.next()) {
                    if (rows.getInt(1) == event.key()) {
                        throw new IllegalArgumentException("This booking already exists for the selected event.");
                    }
                    conflict = true;
                }
                if (conflict) throw new IllegalArgumentException("This vendor has a conflicting booking at that time.");
            }
        }
    }

    private static void bindFields(PreparedStatement statement, EventFood booking, int index) throws SQLException {
        statement.setInt(index, booking.foodId());
        statement.setObject(index + 1, booking.servingTime());
        statement.setInt(index + 2, booking.servingsCount());
        statement.setBigDecimal(index + 3, booking.agreedUnitCost());
        if (booking.specialNotes() == null) statement.setNull(index + 4, Types.VARCHAR);
        else statement.setString(index + 4, booking.specialNotes());
    }

    private static void bindKey(PreparedStatement statement, EventFood booking, int index) throws SQLException {
        statement.setInt(index, booking.eventKey());
        statement.setInt(index + 1, booking.foodId());
        statement.setObject(index + 2, booking.servingTime());
    }

    private static EventFood read(ResultSet rows) throws SQLException {
        return new EventFood(rows.getInt("event_id"), rows.getInt("food_id"), rows.getObject("serving_time", LocalTime.class), rows.getInt("servings_count"), rows.getBigDecimal("agreed_unit_cost"), rows.getString("special_notes"));
    }
}
