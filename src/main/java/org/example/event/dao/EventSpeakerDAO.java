package org.example.event.dao;

import org.example.event.model.EventSpeaker;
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

public final class EventSpeakerDAO {
    public List<EventSpeaker> list(User actor, int eventId) throws SQLException {
        try (var connection = EventDAO.readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
            EventDAO.ownedEvent(connection, actor, eventId, false);
            try (var statement = connection.prepareStatement("""
                    SELECT event_id,speaker_id,session_time,topic,agreed_fee
                    FROM aura_events.event_speaker WHERE event_id=? ORDER BY session_time,speaker_id
                    """)) {
                statement.setInt(1, eventId);
                try (var rows = statement.executeQuery()) {
                    var result = new ArrayList<EventSpeaker>();
                    while (rows.next()) result.add(read(rows));
                    return result;
                }
            }
        }
    }

    public void create(User actor, EventSpeaker booking) throws SQLException {
        write(actor, null, booking);
    }

    public void update(User actor, EventSpeaker original, EventSpeaker draft) throws SQLException {
        if (!original.eventKey().equals(draft.eventKey())) {
            throw new IllegalArgumentException("A booking cannot move to another event.");
        }
        write(actor, original, draft);
    }

    public void remove(User actor, EventSpeaker original) throws SQLException {
        write(actor, original, null);
    }

    private void write(User actor, EventSpeaker original, EventSpeaker draft) throws SQLException {
        EventSpeaker target = original == null ? draft : original;
        BookingTransaction.run(actor, target.eventKey(), (connection, event) -> {
            lockVendors(connection, target.speakerId(), draft == null ? target.speakerId() : draft.speakerId());
            if (original != null) checkOriginal(connection, original);
            if (draft != null) {
                BookingTransaction.requireSchedule(event, draft.sessionTime(), null);
                checkConflict(connection, event, original, draft);
            }

            if (original == null) {
                try (var statement = connection.prepareStatement("""
                        INSERT INTO aura_events.event_speaker (event_id,speaker_id,session_time,topic,agreed_fee)
                        VALUES (?,?,?,?,?)
                        """)) {
                    statement.setInt(1, draft.eventKey());
                    bindFields(statement, draft, 2);
                    BookingTransaction.requireOne(statement);
                }
            } else if (draft == null) {
                try (var statement = connection.prepareStatement("DELETE FROM aura_events.event_speaker WHERE event_id=? AND speaker_id=? AND session_time=?")) {
                    bindKey(statement, original, 1);
                    BookingTransaction.requireOne(statement);
                }
            } else {
                try (var statement = connection.prepareStatement("""
                        UPDATE aura_events.event_speaker SET speaker_id=?,session_time=?,topic=?,agreed_fee=?
                        WHERE event_id=? AND speaker_id=? AND session_time=?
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
                SELECT speaker_id FROM aura_events.speaker
                WHERE speaker_id IN (?,?) ORDER BY speaker_id FOR NO KEY UPDATE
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

    private static void checkOriginal(Connection connection, EventSpeaker original) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT event_id,speaker_id,session_time,topic,agreed_fee FROM aura_events.event_speaker WHERE event_id=? AND speaker_id=? AND session_time=? FOR UPDATE
                """)) {
            bindKey(statement, original, 1);
            try (var rows = statement.executeQuery()) {
                if (!rows.next() || !read(rows).equals(original)) throw BookingTransaction.stale();
            }
        }
    }

    private static void checkConflict(Connection connection, Event event, EventSpeaker original, EventSpeaker draft)
            throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT b.event_id FROM aura_events.event_speaker b JOIN aura_events.event e ON e.event_id=b.event_id
                WHERE b.speaker_id=? AND e.event_date=?
                  AND b.session_time=? AND (e.status<>'Cancelled' OR b.event_id=?)
                  AND NOT (? AND b.event_id=? AND b.speaker_id=? AND b.session_time=?)
                """)) {
            statement.setInt(1, draft.speakerId());
            statement.setObject(2, event.date());
            statement.setObject(3, draft.sessionTime());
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

    private static void bindFields(PreparedStatement statement, EventSpeaker booking, int index) throws SQLException {
        statement.setInt(index, booking.speakerId());
        statement.setObject(index + 1, booking.sessionTime());
        statement.setString(index + 2, booking.topic());
        statement.setBigDecimal(index + 3, booking.agreedFee());
    }

    private static void bindKey(PreparedStatement statement, EventSpeaker booking, int index) throws SQLException {
        statement.setInt(index, booking.eventKey());
        statement.setInt(index + 1, booking.speakerId());
        statement.setObject(index + 2, booking.sessionTime());
    }

    private static EventSpeaker read(ResultSet rows) throws SQLException {
        return new EventSpeaker(rows.getInt("event_id"), rows.getInt("speaker_id"), rows.getObject("session_time", LocalTime.class), rows.getString("topic"), rows.getBigDecimal("agreed_fee"));
    }
}
