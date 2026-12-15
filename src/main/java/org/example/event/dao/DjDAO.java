package org.example.event.dao;

import org.example.event.model.DJ;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public final class DjDAO {
    public List<DJ> list(User actor) throws SQLException {
        try (var connection = DatabaseConnection.open()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
            try (var statement = connection.prepareStatement("""
                    SELECT dj_id, full_name, stage_name, phone, music_genre, hourly_rate
                    FROM aura_events.dj ORDER BY dj_id
                    """); var rows = statement.executeQuery()) {
                var result = new ArrayList<DJ>();
                while (rows.next()) result.add(read(rows));
                connection.commit();
                return result;
            }
        }
    }

    public DJ create(User actor, DJ item) throws SQLException {
        return save(actor, null, item);
    }

    public DJ update(User actor, DJ original, DJ item) throws SQLException {
        if (original == null || original.djId() != item.djId()) {
            throw new IllegalArgumentException("Select the original catalog record.");
        }
        return save(actor, original, item);
    }

    private DJ save(User actor, DJ original, DJ item) throws SQLException {
        boolean create = original == null;
        String sql = create ? """
                INSERT INTO aura_events.dj (full_name, stage_name, phone, music_genre, hourly_rate)
                VALUES (?, ?, ?, ?, ?) RETURNING dj_id
                """ : """
                UPDATE aura_events.dj SET full_name = ?, stage_name = ?, phone = ?, music_genre = ?, hourly_rate = ?
                WHERE dj_id = ?
                """;
        try (var connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
                // Serialize the Java duplicate-name check with catalog writes.
                try (var lock = connection.prepareStatement("LOCK TABLE aura_events.dj IN SHARE ROW EXCLUSIVE MODE")) {
                    lock.execute();
                }
                if (!create) {
                    try (var current = connection.prepareStatement("""
                            SELECT dj_id, full_name, stage_name, phone, music_genre, hourly_rate
                            FROM aura_events.dj WHERE dj_id = ?
                            """)) {
                        current.setInt(1, original.djId());
                        try (var rows = current.executeQuery()) {
                            if (!rows.next() || !read(rows).equals(original)) {
                                throw new IllegalArgumentException("This catalog record changed. Reopen the tab and try again.");
                            }
                        }
                    }
                }
                try (var names = connection.prepareStatement("""
                        SELECT full_name FROM aura_events.dj WHERE ? OR dj_id <> ?
                        """)) {
                    names.setBoolean(1, create);
                    names.setInt(2, item.djId());
                    try (var rows = names.executeQuery()) {
                        while (rows.next()) {
                            if (item.fullName().equalsIgnoreCase(rows.getString(1))) {
                                throw new IllegalArgumentException("A record with that name already exists.");
                            }
                        }
                    }
                }
                DJ saved = item;
                try (var statement = connection.prepareStatement(sql)) {
                    statement.setString(1, item.fullName());
                    statement.setString(2, item.stageName());
                    statement.setString(3, item.phone());
                    statement.setString(4, item.musicGenre());
                    statement.setBigDecimal(5, item.hourlyRate());
                    if (create) {
                        try (var rows = statement.executeQuery()) {
                            if (!rows.next()) throw new SQLException("No catalog ID was generated.");
                            saved = new DJ(rows.getInt(1), item.fullName(), item.stageName(), item.phone(), item.musicGenre(), item.hourlyRate());
                        }
                    } else {
                        statement.setInt(6, item.djId());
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

    private DJ read(ResultSet rows) throws SQLException {
        return new DJ(rows.getInt("dj_id"), rows.getString("full_name"), rows.getString("stage_name"), rows.getString("phone"), rows.getString("music_genre"), rows.getBigDecimal("hourly_rate"));
    }
}
