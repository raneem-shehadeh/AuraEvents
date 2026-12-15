package org.example.event.dao;

import org.example.event.model.Speaker;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public final class SpeakerDAO {
    public List<Speaker> list(User actor) throws SQLException {
        try (var connection = DatabaseConnection.open()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
            try (var statement = connection.prepareStatement("""
                    SELECT speaker_id, name, specialty, phone, email, organization
                    FROM aura_events.speaker ORDER BY speaker_id
                    """); var rows = statement.executeQuery()) {
                var result = new ArrayList<Speaker>();
                while (rows.next()) result.add(read(rows));
                connection.commit();
                return result;
            }
        }
    }

    public Speaker create(User actor, Speaker item) throws SQLException {
        return save(actor, null, item);
    }

    public Speaker update(User actor, Speaker original, Speaker item) throws SQLException {
        if (original == null || original.speakerId() != item.speakerId()) {
            throw new IllegalArgumentException("Select the original catalog record.");
        }
        return save(actor, original, item);
    }

    private Speaker save(User actor, Speaker original, Speaker item) throws SQLException {
        boolean create = original == null;
        String sql = create ? """
                INSERT INTO aura_events.speaker (name, specialty, phone, email, organization)
                VALUES (?, ?, ?, ?, ?) RETURNING speaker_id
                """ : """
                UPDATE aura_events.speaker SET name = ?, specialty = ?, phone = ?, email = ?, organization = ?
                WHERE speaker_id = ?
                """;
        try (var connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
                // Serialize the Java duplicate-name check with catalog writes.
                try (var lock = connection.prepareStatement("LOCK TABLE aura_events.speaker IN SHARE ROW EXCLUSIVE MODE")) {
                    lock.execute();
                }
                if (!create) {
                    try (var current = connection.prepareStatement("""
                            SELECT speaker_id, name, specialty, phone, email, organization
                            FROM aura_events.speaker WHERE speaker_id = ?
                            """)) {
                        current.setInt(1, original.speakerId());
                        try (var rows = current.executeQuery()) {
                            if (!rows.next() || !read(rows).equals(original)) {
                                throw new IllegalArgumentException("This catalog record changed. Reopen the tab and try again.");
                            }
                        }
                    }
                }
                try (var names = connection.prepareStatement("""
                        SELECT name FROM aura_events.speaker WHERE ? OR speaker_id <> ?
                        """)) {
                    names.setBoolean(1, create);
                    names.setInt(2, item.speakerId());
                    try (var rows = names.executeQuery()) {
                        while (rows.next()) {
                            if (item.name().equalsIgnoreCase(rows.getString(1))) {
                                throw new IllegalArgumentException("A record with that name already exists.");
                            }
                        }
                    }
                }
                Speaker saved = item;
                try (var statement = connection.prepareStatement(sql)) {
                    statement.setString(1, item.name());
                    statement.setString(2, item.specialty());
                    statement.setString(3, item.phone());
                    statement.setString(4, item.email());
                    if (item.organization() == null) statement.setNull(5, Types.VARCHAR);
                    else statement.setString(5, item.organization());
                    if (create) {
                        try (var rows = statement.executeQuery()) {
                            if (!rows.next()) throw new SQLException("No catalog ID was generated.");
                            saved = new Speaker(rows.getInt(1), item.name(), item.specialty(), item.phone(), item.email(), item.organization());
                        }
                    } else {
                        statement.setInt(6, item.speakerId());
                        if (statement.executeUpdate() != 1) {
                            throw new IllegalArgumentException("This catalog record no longer exists.");
                        }
                    }
                }
                connection.commit();
                return saved;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                if (failure instanceof SQLException invalid && "23514".equals(invalid.getSQLState())) {
                    throw new IllegalArgumentException("Check the catalog fields and try again.");
                }
                throw failure;
            }
        }
    }

    private Speaker read(ResultSet rows) throws SQLException {
        return new Speaker(rows.getInt("speaker_id"), rows.getString("name"), rows.getString("specialty"), rows.getString("phone"), rows.getString("email"), rows.getString("organization"));
    }
}
