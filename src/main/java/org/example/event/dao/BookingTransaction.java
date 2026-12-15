package org.example.event.dao;

import org.example.event.model.Event;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;
import org.postgresql.util.PSQLException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalTime;

final class BookingTransaction {
    @FunctionalInterface
    interface Operation { void run(Connection connection, Event event) throws SQLException; }

    private BookingTransaction() {}

    static void run(User actor, int eventId, Operation operation) throws SQLException {
        try (var connection = DatabaseConnection.open()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                try (var clock = connection.prepareStatement("SET LOCAL TIME ZONE 'Asia/Gaza'")) {
                    clock.execute();
                }
                UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
                Event event = EventDAO.ownedEvent(connection, actor, eventId, true);
                operation.run(connection, event);
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                if (failure instanceof PSQLException postgres && postgres.getServerErrorMessage() != null) {
                    String message = postgres.getServerErrorMessage().getMessage();
                    if ("23505".equals(postgres.getSQLState())) {
                        throw new IllegalArgumentException("This booking already exists for the selected event.");
                    }
                    if ("23503".equals(postgres.getSQLState())) {
                        throw new IllegalArgumentException("The selected event or vendor is no longer available.");
                    }
                    if ("Vendor bookings can be changed only for current Planning events.".equals(message)) {
                        throw new IllegalArgumentException(message);
                    }
                }
                throw failure;
            }
        }
    }

    static void requireSchedule(Event event, LocalTime start, LocalTime end) {
        if (start.isBefore(event.startTime()) || !start.isBefore(event.endTime())
                || (end != null && end.isAfter(event.endTime()))) {
            throw new IllegalArgumentException("The booking must fit within the event schedule.");
        }
    }

    static void requireOne(PreparedStatement statement) throws SQLException {
        if (statement.executeUpdate() != 1) throw stale();
    }

    static IllegalArgumentException stale() {
        return new IllegalArgumentException("This booking changed or no longer exists. Reopen the tab and try again.");
    }
}
