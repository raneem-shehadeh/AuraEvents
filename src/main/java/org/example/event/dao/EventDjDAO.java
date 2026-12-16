package org.example.event.dao;

import org.example.event.model.EventDJ;
import org.example.event.model.Event;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public final class EventDjDAO {
    public List<EventDJ> list(User actor, int eventId) throws SQLException {
        try (var connection = EventDAO.readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
            EventDAO.ownedEvent(connection, actor, eventId, false);
            try (var statement = connection.prepareStatement("""
                    SELECT event_id,dj_id,performance_start,performance_end,agreed_cost
                    FROM aura_events.event_dj WHERE event_id=? ORDER BY performance_start,dj_id
                    """)) {
                statement.setInt(1, eventId);
                try (var rows = statement.executeQuery()) {
                    var result = new ArrayList<EventDJ>();
                    while (rows.next()) result.add(read(rows));
                    return result;
                }
            }
        }
    }

    public void create(User actor, EventDJ booking) throws SQLException {
        write(actor, null, booking);
    }

    public void update(User actor, EventDJ original, EventDJ draft) throws SQLException {
        if (!original.eventKey().equals(draft.eventKey())) {
            throw new IllegalArgumentException("A booking cannot move to another event.");
        }
        write(actor, original, draft);
    }

    public void remove(User actor, EventDJ original) throws SQLException {
        write(actor, original, null);
    }

    private void write(User actor, EventDJ original, EventDJ draft) throws SQLException {
        EventDJ target = original == null ? draft : original;
        BookingTransaction.run(actor, target.eventKey(), (connection, event) -> {
            lockVendors(connection, target.djId(), draft == null ? target.djId() : draft.djId());
            if (original != null) checkOriginal(connection, original);
            if (draft != null) {
                BookingTransaction.requireSchedule(event, draft.performanceStart(), draft.performanceEnd());
                checkConflict(connection, event, original, draft);
            }

            if (original == null) {
                try (var statement = connection.prepareStatement("""
                        INSERT INTO aura_events.event_dj (event_id,dj_id,performance_start,performance_end,agreed_cost)
                        VALUES (?,?,?,?,?)
                        """)) {
                    statement.setInt(1, draft.eventKey());
                    bindFields(statement, draft, 2);
                    BookingTransaction.requireOne(statement);
                }
            } else if (draft == null) {
                try (var statement = connection.prepareStatement("DELETE FROM aura_events.event_dj WHERE event_id=? AND dj_id=?")) {
                    bindKey(statement, original, 1);
                    BookingTransaction.requireOne(statement);
                }
            } else {
                try (var statement = connection.prepareStatement("""
                        UPDATE aura_events.event_dj SET dj_id=?,performance_start=?,performance_end=?,agreed_cost=?
                        WHERE event_id=? AND dj_id=?
                        """)) {
                    bindFields(statement, draft, 1);
                    bindKey(statement, original, 5);
                    BookingTransaction.requireOne(statement);
                }
            }
        });
    }

    private static void lockVendors(Connection connection, int original, int proposed) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT dj_id FROM aura_events.dj
                WHERE dj_id IN (?,?) ORDER BY dj_id FOR NO KEY UPDATE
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

    private static void checkOriginal(Connection connection, EventDJ original) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT event_id,dj_id,performance_start,performance_end,agreed_cost FROM aura_events.event_dj WHERE event_id=? AND dj_id=? FOR UPDATE
                """)) {
            bindKey(statement, original, 1);
            try (var rows = statement.executeQuery()) {
                if (!rows.next() || !read(rows).equals(original)) throw BookingTransaction.stale();
            }
        }
    }

    private static void checkConflict(Connection connection, Event event, EventDJ original, EventDJ draft)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT b.event_id FROM aura_events.event_dj b JOIN aura_events.event e ON e.event_id=b.event_id
                WHERE b.dj_id=? AND e.event_date=?
                  AND (b.event_id=? OR (e.status<>'Cancelled' AND b.performance_start<? AND b.performance_end>?))
                  AND NOT (? AND b.event_id=? AND b.dj_id=?)
                """)) {
            statement.setInt(1, draft.djId());
            statement.setObject(2, event.date());
            statement.setInt(3, event.key());
            statement.setObject(4, draft.performanceEnd());
            statement.setObject(5, draft.performanceStart());
            statement.setBoolean(6, original != null);
            bindKey(statement, original == null ? draft : original, 7);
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

    private static void bindFields(PreparedStatement statement, EventDJ booking, int index) throws SQLException {
        statement.setInt(index, booking.djId());
        statement.setObject(index + 1, booking.performanceStart());
        statement.setObject(index + 2, booking.performanceEnd());
        statement.setBigDecimal(index + 3, booking.agreedCost());
    }

    private static void bindKey(PreparedStatement statement, EventDJ booking, int index) throws SQLException {
        statement.setInt(index, booking.eventKey());
        statement.setInt(index + 1, booking.djId());
    }

    private static EventDJ read(ResultSet rows) throws SQLException {
        return new EventDJ(rows.getInt("event_id"), rows.getInt("dj_id"), rows.getObject("performance_start", LocalTime.class), rows.getObject("performance_end", LocalTime.class), rows.getBigDecimal("agreed_cost"));
    }
}
