package org.example.event.dao;

import org.example.event.model.Employee;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;
import org.example.event.util.PasswordHashes;
import org.example.event.util.SchemaValidation;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Locale;
import java.util.List;
import java.util.ArrayList;

public final class UserDAO {
    private static final String PROFILE_COLUMNS =
            "user_id, first_name, last_name, email, phone, hire_date, role, is_active";

    public static final class SessionExpired extends IllegalArgumentException {
        private SessionExpired() {
            super("Your account has changed. Sign in again.");
        }
    }

    static void verifyCurrent(Connection connection, User actor, Role... allowed) throws SQLException {
        if (actor == null) throw new SessionExpired();
        String sql = "SELECT role, is_active FROM aura_events.\"user\" WHERE user_id = ?";
        if (!connection.getAutoCommit() && !connection.isReadOnly()) sql += " FOR SHARE";
        try (var statement = connection.prepareStatement(sql)) {
            statement.setInt(1, actor.employeeKey());
            try (var rows = statement.executeQuery()) {
                if (!rows.next() || !rows.getBoolean("is_active") || !actor.role().toString().equals(rows.getString("role"))) {
                    throw new SessionExpired();
                }
            }
        }
        if (!List.of(allowed).contains(actor.role())) {
            throw new IllegalArgumentException("Your role does not allow this operation.");
        }
    }

    public List<Employee> listStaff(User actor) throws SQLException {
        try (var connection = DatabaseConnection.open()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            verifyCurrent(connection, actor, Role.MANAGER);
            try (var statement = connection.prepareStatement("SELECT " + PROFILE_COLUMNS
                    + " FROM aura_events.\"user\" WHERE role <> 'Manager' ORDER BY user_id");
                 var rows = statement.executeQuery()) {
                var staff = new ArrayList<Employee>();
                while (rows.next()) staff.add(readProfile(rows));
                connection.commit();
                return staff;
            }
        }
    }

    public Employee createStaff(User actor, Employee staff, String password) throws SQLException {
        if (password == null || password.length() < 8) {
            throw new IllegalArgumentException("Enter an initial password with at least 8 characters.");
        }
        validateStaff(staff);
        return writeStaff(actor, staff, password, null);
    }

    public Employee updateStaff(User actor, Employee staff) throws SQLException {
        validateStaff(staff);
        return writeStaff(actor, staff, null, null);
    }

    public Employee setStaffActive(User actor, Employee staff, boolean active) throws SQLException {
        return writeStaff(actor, staff, null, active);
    }

    public void deleteStaff(User actor, Employee staff) throws SQLException {
        if (staff == null) throw new IllegalArgumentException("Select an employee to delete.");
        try (var connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                verifyCurrent(connection, actor, Role.MANAGER);
                Employee current = lockStaff(connection, actor, staff.key());
                int id = current.key();
                if (id >= 1234567890 && id <= 1234567893) {
                    throw new IllegalArgumentException("Official accounts cannot be deleted.");
                }
                if (hasReferences(connection, id)) {
                    throw new IllegalArgumentException(
                            "This employee has historical event or ticket records and cannot be deleted. Deactivate the account instead.");
                }
                try (var statement = connection.prepareStatement(
                        "DELETE FROM aura_events.\"user\" WHERE user_id = ?")) {
                    statement.setInt(1, id);
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | RuntimeException error) {
                connection.rollback();
                throw error;
            }
        }
    }

    private static boolean hasReferences(Connection connection, int userId) throws SQLException {
        String sql = "SELECT 1 FROM aura_events.event WHERE organizer_id = ? "
                + "UNION ALL SELECT 1 FROM aura_events.ticket WHERE sold_by_user_id = ? LIMIT 1";
        try (var statement = connection.prepareStatement(sql)) {
            statement.setInt(1, userId);
            statement.setInt(2, userId);
            try (var rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    private Employee writeStaff(User actor, Employee staff, String password, Boolean active) throws SQLException {
        boolean create = password != null;
        try (var connection = DatabaseConnection.open()) {
            connection.setAutoCommit(false);
            try {
                verifyCurrent(connection, actor, Role.MANAGER);
                Employee current = create ? null : lockStaff(connection, actor, staff.key());
                if (current != null) {
                    Role nextRole = active == null ? staff.accountRole() : current.accountRole();
                    boolean nextActive = active == null ? staff.isActive() : active;
                    protectOfficial(current, nextRole, nextActive);
                }
                String command;
                if (create) {
                    command = """
                            INSERT INTO aura_events."user" (first_name,last_name,email,phone,hire_date,role,is_active,password_hash)
                            VALUES (?,?,?,?,?,?,?,?)
                            """;
                } else if (active != null) {
                    command = "UPDATE aura_events.\"user\" SET is_active = ? WHERE user_id = ?";
                } else {
                    command = """
                            UPDATE aura_events."user" SET first_name=?,last_name=?,email=?,phone=?,hire_date=?,role=?,is_active=?
                            WHERE user_id=?
                            """;
                }
                Employee saved;
                try (var statement = connection.prepareStatement(command + " RETURNING " + PROFILE_COLUMNS)) {
                    if (active != null) {
                        statement.setBoolean(1, active);
                        statement.setInt(2, current.key());
                    } else {
                        bindStaff(statement, staff);
                        if (create) statement.setString(8, PasswordHashes.hash(password));
                        else statement.setInt(8, current.key());
                    }
                    try (var rows = statement.executeQuery()) {
                        if (!rows.next()) throw new IllegalArgumentException("This staff record no longer exists.");
                        saved = readProfile(rows);
                    }
                }
                connection.commit();
                return saved;
            } catch (SQLException | RuntimeException failure) {
                connection.rollback();
                if (failure instanceof SQLException sqlFailure) throw staffError(sqlFailure);
                throw failure;
            }
        }
    }

    private static Employee lockStaff(Connection connection, User actor, int id) throws SQLException {
        if (actor.employeeKey() == id) throw new IllegalArgumentException("Use My Profile to edit your own account.");
        try (var statement = connection.prepareStatement("SELECT " + PROFILE_COLUMNS
                + " FROM aura_events.\"user\" WHERE user_id = ? FOR UPDATE")) {
            statement.setInt(1, id);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("This staff record no longer exists.");
                Employee staff = readProfile(rows);
                if (staff.accountRole() == Role.MANAGER) {
                    throw new IllegalArgumentException("Manager accounts cannot be changed in Employees.");
                }
                return staff;
            }
        }
    }

    static void protectOfficial(Employee current, Role nextRole, boolean nextActive) {
        int id = current.key();
        if (id >= 1234567890 && id <= 1234567893
                && (current.accountRole() != nextRole || current.isActive() != nextActive)) {
            throw new IllegalArgumentException("The role and status of an official account cannot be changed.");
        }
    }

    private static void validateStaff(Employee staff) {
        if (staff.accountRole() == null || staff.accountRole() == Role.MANAGER
                || staff.hireDate() == null || staff.hireDate().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Choose an allowed role and a hire date no later than today.");
        }
    }

    private static void bindStaff(PreparedStatement statement, Employee staff) throws SQLException {
        statement.setString(1, staff.firstName());
        statement.setString(2, staff.lastName());
        statement.setString(3, staff.email());
        statement.setString(4, staff.phone());
        statement.setObject(5, staff.hireDate());
        statement.setString(6, staff.role());
        statement.setBoolean(7, staff.isActive());
    }

    private static SQLException staffError(SQLException failure) {
        String state = failure.getSQLState();
        if ("23505".equals(state)) throw new IllegalArgumentException("This email address is already in use.");
        if ("P0001".equals(state)) throw new IllegalArgumentException("Reassign their events first.");
        if ("23514".equals(state)) {
            String detail = failure.getMessage();
            if (detail != null && detail.contains("has records tied to role")) {
                throw new IllegalArgumentException("This role is tied to existing events or ticket sales.");
            }
            throw new IllegalArgumentException("Check the staff fields and try again.");
        }
        return failure;
    }

    public Employee authenticate(int id, String password) throws SQLException {
        String sql = "SELECT " + PROFILE_COLUMNS + ", password_hash FROM aura_events.\"user\""
                + " WHERE user_id = ? AND is_active";
        try (var connection = DatabaseConnection.open();
             var statement = connection.prepareStatement(sql)) {
            statement.setInt(1, id);
            try (var rows = statement.executeQuery()) {
                return rows.next() && PasswordHashes.verify(password, rows.getString("password_hash"))
                        ? readProfile(rows) : null;
            }
        }
    }

    public Employee saveOwnProfile(User actor, String first, String last, String email, String phone)
            throws SQLException {
        if (actor == null) throw new IllegalArgumentException("Sign in before editing your profile.");
        first = SchemaValidation.required(first, "First name");
        last = SchemaValidation.required(last, "Last name");
        email = SchemaValidation.email(email);
        phone = SchemaValidation.phone(phone);
        String sql = """
                UPDATE aura_events."user" SET first_name = ?, last_name = ?, email = ?, phone = ?
                WHERE user_id = ? AND is_active AND role = ?
                RETURNING
                """ + PROFILE_COLUMNS;
        try (var connection = DatabaseConnection.open();
             var statement = connection.prepareStatement(sql)) {
            statement.setString(1, first);
            statement.setString(2, last);
            statement.setString(3, email);
            statement.setString(4, phone);
            statement.setInt(5, actor.employeeKey());
            statement.setString(6, actor.role().toString());
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("Your account can no longer edit this profile.");
                return readProfile(rows);
            }
        } catch (SQLException failure) {
            if ("23505".equals(failure.getSQLState())) {
                throw new IllegalArgumentException("This email address is already in use.");
            }
            if ("23514".equals(failure.getSQLState())) {
                throw new IllegalArgumentException("Check the profile fields and try again.");
            }
            throw failure;
        }
    }

    private static Employee readProfile(ResultSet rows) throws SQLException {
        return new Employee(rows.getInt("user_id"), rows.getString("first_name"), rows.getString("last_name"),
                rows.getString("email"), rows.getString("phone"),
                Role.valueOf(rows.getString("role").toUpperCase(Locale.ROOT)),
                rows.getObject("hire_date", LocalDate.class), rows.getBoolean("is_active"), null);
    }
}
