package org.example.event.dao;

import org.example.event.model.Client;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class ClientDAO {
    public record Activity(Client client, int eventCount, LocalDate lastEvent) {}

    public List<Activity> listWithActivity(User actor, LocalDate today) throws SQLException {
        String sql = """
                SELECT c.client_id, c.client_name, c.phone, c.email, c.address, c.contact_person,
                       count(e.event_id) AS event_count,
                       max(e.event_date) FILTER (WHERE e.event_date <= ?) AS last_event
                FROM aura_events.client c
                LEFT JOIN aura_events.event e ON e.client_id = c.client_id
                GROUP BY c.client_id ORDER BY c.client_id
                """;
        try (var connection = DatabaseConnection.open()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            UserDAO.verifyCurrent(connection, actor, Role.MANAGER, Role.ORGANIZER);
            try (var statement = connection.prepareStatement(sql)) {
                statement.setObject(1, today);
                try (var rows = statement.executeQuery()) {
                    var result = new ArrayList<Activity>();
                    while (rows.next()) {
                        var client = new Client(rows.getInt("client_id"), rows.getString("client_name"),
                                rows.getString("phone"), rows.getString("email"), rows.getString("address"),
                                rows.getString("contact_person"));
                        result.add(new Activity(client, rows.getInt("event_count"), rows.getObject("last_event", LocalDate.class)));
                    }
                    connection.commit();
                    return result;
                }
            }
        }
    }

    public Client create(User actor, Client client) throws SQLException {
        String sql = """
                INSERT INTO aura_events.client (client_name, phone, email, address, contact_person)
                VALUES (?, ?, ?, ?, ?) RETURNING client_id
                """;
        try (var connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                UserDAO.verifyCurrent(connection, actor, Role.MANAGER, Role.ORGANIZER);
                try (var statement = connection.prepareStatement(sql)) {
                    bind(statement, client);
                    try (var rows = statement.executeQuery()) {
                        if (!rows.next()) throw new SQLException("No client ID was generated.");
                        var saved = new Client(rows.getInt(1), client.name(), client.phone(), client.email(),
                                client.address(), client.contact());
                        connection.commit();
                        return saved;
                    }
                }
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                throw failure;
            }
        }
    }

    public Client update(User actor, Client client) throws SQLException {
        change(actor, client, """
                UPDATE aura_events.client SET client_name = ?, phone = ?, email = ?, address = ?, contact_person = ?
                WHERE client_id = ?
                """, false);
        return client;
    }

    public void delete(User actor, Client client) throws SQLException {
        change(actor, client, "DELETE FROM aura_events.client WHERE client_id = ?", true);
    }

    private void change(User actor, Client client, String sql, boolean delete) throws SQLException {
        try (Connection connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                if (delete) UserDAO.verifyCurrent(connection, actor, Role.MANAGER);
                else UserDAO.verifyCurrent(connection, actor, Role.MANAGER, Role.ORGANIZER);
                try (var statement = connection.prepareStatement(sql)) {
                    if (!delete) bind(statement, client);
                    statement.setInt(delete ? 1 : 6, client.key());
                    if (statement.executeUpdate() != 1) throw new IllegalArgumentException("This client no longer exists.");
                }
                connection.commit();
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                if (delete && failure instanceof SQLException sqlFailure && "23503".equals(sqlFailure.getSQLState())) {
                    throw new IllegalArgumentException("This client is referenced by an event.");
                }
                throw failure;
            }
        }
    }

    private static void bind(PreparedStatement statement, Client client) throws SQLException {
        statement.setString(1, client.name());
        statement.setString(2, client.phone());
        statement.setString(3, client.email());
        statement.setString(4, client.address());
        statement.setString(5, client.contact());
    }
}
