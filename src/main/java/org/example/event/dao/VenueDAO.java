package org.example.event.dao;

import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.model.Venue;
import org.example.event.util.DatabaseConnection;

import java.sql.SQLException;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.List;

public final class VenueDAO {
    public List<Venue> list(User actor) throws SQLException {
        try (var connection = DatabaseConnection.open()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
            try (var statement = connection.prepareStatement("""
                    SELECT venue_id, venue_name, city, address, capacity, rental_cost
                    FROM aura_events.venue ORDER BY venue_id
                    """); var rows = statement.executeQuery()) {
                var result = new ArrayList<Venue>();
                while (rows.next()) {
                    result.add(new Venue(rows.getInt("venue_id"), rows.getString("venue_name"), rows.getString("city"),
                            rows.getString("address"), rows.getInt("capacity"), rows.getBigDecimal("rental_cost")));
                }
                connection.commit();
                return result;
            }
        }
    }

    public Venue create(User actor, Venue venue) throws SQLException {
        return save(actor, venue, true);
    }

    public Venue update(User actor, Venue venue) throws SQLException {
        return save(actor, venue, false);
    }

    private Venue save(User actor, Venue venue, boolean create) throws SQLException {
        if (venue.capacity() > 999999) throw new IllegalArgumentException("Enter a capacity of up to six digits.");
        String sql = create ? """
                INSERT INTO aura_events.venue (city, address, capacity, rental_cost, venue_name)
                VALUES (?, ?, ?, ?, ?) RETURNING venue_id
                """ : """
                UPDATE aura_events.venue SET city = ?, address = ?, capacity = ?, rental_cost = ?
                WHERE venue_id = ? AND venue_name = ?
                """;
        try (var connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
                if (create) {
                    // Serialize the duplicate-name check and insert without adding a schema constraint.
                    try (var lock = connection.prepareStatement("LOCK TABLE aura_events.venue IN SHARE ROW EXCLUSIVE MODE")) {
                        lock.execute();
                    }
                    try (var duplicate = connection.prepareStatement("""
                            SELECT 1 FROM aura_events.venue WHERE lower(venue_name) = lower(?)
                            """)) {
                        duplicate.setString(1, venue.name());
                        try (var rows = duplicate.executeQuery()) {
                            if (rows.next()) throw new IllegalArgumentException("A record with that name already exists.");
                        }
                    }
                }
                Venue saved = venue;
                try (var statement = connection.prepareStatement(sql)) {
                    statement.setString(1, venue.city());
                    statement.setString(2, venue.address());
                    statement.setInt(3, venue.capacity());
                    statement.setBigDecimal(4, venue.rentalCost());
                    if (create) {
                        statement.setString(5, venue.name());
                        try (var rows = statement.executeQuery()) {
                            if (!rows.next()) throw new SQLException("No venue ID was generated.");
                            saved = new Venue(rows.getInt(1), venue.name(), venue.city(), venue.address(),
                                    venue.capacity(), venue.rentalCost());
                        }
                    } else {
                        statement.setInt(5, venue.venueId());
                        statement.setString(6, venue.name());
                        if (statement.executeUpdate() != 1) {
                            throw new IllegalArgumentException("The venue no longer exists or its name cannot be changed.");
                        }
                    }
                }
                connection.commit();
                return saved;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                if (failure instanceof SQLException sqlFailure && "P0001".equals(sqlFailure.getSQLState())
                        && !create) {
                    throw new IllegalArgumentException("Capacity must cover the tickets already sold.");
                }
                throw failure;
            }
        }
    }
}
