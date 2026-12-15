package org.example.event.dao;

import org.example.event.model.Food;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;

public final class FoodDAO {
    public List<Food> list(User actor) throws SQLException {
        try (var connection = DatabaseConnection.open()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
            try (var statement = connection.prepareStatement("""
                    SELECT food_id, menu_name, category, cost_per_person, description
                    FROM aura_events.food ORDER BY food_id
                    """); var rows = statement.executeQuery()) {
                var result = new ArrayList<Food>();
                while (rows.next()) result.add(read(rows));
                connection.commit();
                return result;
            }
        }
    }

    public Food create(User actor, Food item) throws SQLException {
        return save(actor, null, item);
    }

    public Food update(User actor, Food original, Food item) throws SQLException {
        if (original == null || original.foodId() != item.foodId()) {
            throw new IllegalArgumentException("Select the original catalog record.");
        }
        return save(actor, original, item);
    }

    private Food save(User actor, Food original, Food item) throws SQLException {
        boolean create = original == null;
        String sql = create ? """
                INSERT INTO aura_events.food (menu_name, category, cost_per_person, description)
                VALUES (?, ?, ?, ?) RETURNING food_id
                """ : """
                UPDATE aura_events.food SET menu_name = ?, category = ?, cost_per_person = ?, description = ?
                WHERE food_id = ?
                """;
        try (var connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
                // Serialize the Java duplicate-name check with catalog writes.
                try (var lock = connection.prepareStatement("LOCK TABLE aura_events.food IN SHARE ROW EXCLUSIVE MODE")) {
                    lock.execute();
                }
                if (!create) {
                    try (var current = connection.prepareStatement("""
                            SELECT food_id, menu_name, category, cost_per_person, description
                            FROM aura_events.food WHERE food_id = ?
                            """)) {
                        current.setInt(1, original.foodId());
                        try (var rows = current.executeQuery()) {
                            if (!rows.next() || !read(rows).equals(original)) {
                                throw new IllegalArgumentException("This catalog record changed. Reopen the tab and try again.");
                            }
                        }
                    }
                }
                try (var names = connection.prepareStatement("""
                        SELECT menu_name FROM aura_events.food WHERE ? OR food_id <> ?
                        """)) {
                    names.setBoolean(1, create);
                    names.setInt(2, item.foodId());
                    try (var rows = names.executeQuery()) {
                        while (rows.next()) {
                            if (item.menuName().equalsIgnoreCase(rows.getString(1))) {
                                throw new IllegalArgumentException("A record with that name already exists.");
                            }
                        }
                    }
                }
                Food saved = item;
                try (var statement = connection.prepareStatement(sql)) {
                    statement.setString(1, item.menuName());
                    statement.setString(2, item.category());
                    statement.setBigDecimal(3, item.costPerPerson());
                    if (item.description() == null) statement.setNull(4, Types.VARCHAR);
                    else statement.setString(4, item.description());
                    if (create) {
                        try (var rows = statement.executeQuery()) {
                            if (!rows.next()) throw new SQLException("No catalog ID was generated.");
                            saved = new Food(rows.getInt(1), item.menuName(), item.category(), item.costPerPerson(), item.description());
                        }
                    } else {
                        statement.setInt(5, item.foodId());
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

    private Food read(ResultSet rows) throws SQLException {
        return new Food(rows.getInt("food_id"), rows.getString("menu_name"), rows.getString("category"), rows.getBigDecimal("cost_per_person"), rows.getString("description"));
    }
}
