package org.example.event.util;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;

public final class DatabaseConnection {
    private DatabaseConnection() {}

    /** Opens a connection that the caller closes with try-with-resources. */
    public static Connection open() throws SQLException {
        String url = requiredEnvironmentVariable("DB_URL");
        String user = requiredEnvironmentVariable("DB_USER");
        String password = requiredEnvironmentVariable("DB_PASSWORD");
        if (!url.startsWith("jdbc:postgresql://") || url.equals("jdbc:postgresql://")) {
            throw new SQLException("DB_URL must specify a PostgreSQL JDBC host and database.", "08001");
        }

        try {
            Class.forName("org.postgresql.Driver");
        } catch (ClassNotFoundException failure) {
            throw new SQLException("The PostgreSQL JDBC driver is unavailable. Reload the Maven dependencies.", "08001");
        }

        try {
            return DriverManager.getConnection(url, user, password);
        } catch (SQLException failure) {
            String state = failure.getSQLState();
            String message = state != null && state.startsWith("28")
                    ? "PostgreSQL rejected the login. Check DB_USER and DB_PASSWORD."
                    : "Could not connect to PostgreSQL. Check DB_URL and confirm the server is running.";
            // Driver diagnostics can contain connection settings. Keep only the SQL state and error code.
            throw new SQLException(message, state, failure.getErrorCode());
        }
    }

    private static String requiredEnvironmentVariable(String name) throws SQLException {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new SQLException("Set the " + name + " environment variable before connecting to PostgreSQL.", "08001");
        }
        return value;
    }
}
