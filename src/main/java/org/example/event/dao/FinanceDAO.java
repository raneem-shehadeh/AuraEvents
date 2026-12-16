package org.example.event.dao;

import org.example.event.model.EventCosts;
import org.example.event.model.FinanceSnapshot.*;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;
import org.example.event.util.Money;
import org.example.event.util.SchemaValidation;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public final class FinanceDAO {
    private static final String ROWS = """
            WITH speaker AS (SELECT event_id, SUM(agreed_fee) total FROM aura_events.event_speaker GROUP BY event_id),
                 dj AS (SELECT event_id, SUM(agreed_cost) total FROM aura_events.event_dj GROUP BY event_id),
                 food AS (SELECT event_id, SUM(servings_count * agreed_unit_cost) total FROM aura_events.event_food GROUP BY event_id)
            SELECT f.*, e.event_date, e.status, e.client_id, c.client_name, p.payment_status, e.agreed_venue_cost,
                   COALESCE(s.total, 0) speaker_cost, COALESCE(d.total, 0) dj_cost, COALESCE(b.total, 0) food_cost
            FROM aura_events.vw_event_financial_summary f
            JOIN aura_events.event e USING (event_id)
            JOIN aura_events.vw_event_payment_status p USING (event_id)
            JOIN aura_events.client c ON c.client_id = e.client_id
            LEFT JOIN speaker s USING (event_id)
            LEFT JOIN dj d USING (event_id)
            LEFT JOIN food b USING (event_id)
            ORDER BY f.event_id
            """;
    private static final String CHOICES = """
            SELECT event_id, title, (
                EXISTS (SELECT 1 FROM aura_events.event_speaker s WHERE s.event_id = e.event_id)
                OR EXISTS (SELECT 1 FROM aura_events.event_dj d WHERE d.event_id = e.event_id)
                OR EXISTS (SELECT 1 FROM aura_events.event_food f WHERE f.event_id = e.event_id)
            ) has_bookings FROM aura_events.event e ORDER BY event_id
            """;

    private final Connections connections;

    public FinanceDAO() { this(DatabaseConnection::open); }

    FinanceDAO(Connections connections) { this.connections = connections; }

    public List<Row> loadManagerFinance(User actor) throws SQLException { return rows(actor, Role.MANAGER); }
    public List<Row> loadEventBudgets(User actor) throws SQLException { return rows(actor, Role.ACCOUNTANT); }
    public List<Row> loadClientPayments(User actor) throws SQLException { return rows(actor, Role.ACCOUNTANT); }
    public List<Row> loadProfitSummary(User actor) throws SQLException { return rows(actor, Role.ACCOUNTANT); }

    private List<Row> rows(User actor, Role role) throws SQLException {
        return read(actor, role, FinanceDAO::eventRows);
    }

    static List<Row> eventRows(Connection connection) throws SQLException {
        try (var statement = connection.prepareStatement(ROWS)) {
            return collect(statement, r -> new Row(r.getInt("event_id"), r.getString("title"),
                    r.getObject("event_date", LocalDate.class), r.getString("status"), r.getInt("client_id"),
                    r.getString("client_name"), r.getBigDecimal("budget"),
                    new EventCosts(r.getBigDecimal("client_paid_amount"), r.getBigDecimal("agreed_venue_cost"),
                            r.getBigDecimal("speaker_cost"), r.getBigDecimal("dj_cost"), r.getBigDecimal("food_cost")),
                    r.getBigDecimal("remaining_balance"), r.getString("payment_status"),
                    r.getBigDecimal("total_expenses"), r.getBigDecimal("ticket_revenue"), r.getBigDecimal("net_profit")));
        }
    }

    public Vendors loadVendorCosts(User actor, Integer eventId) throws SQLException {
        return read(actor, Role.ACCOUNTANT, connection -> {
            var choices = choices(connection);
            var selected = choices.stream().filter(choice -> Integer.valueOf(choice.id()).equals(eventId)).findFirst()
                    .orElseGet(() -> choices.stream().filter(Choice::hasBookings).findFirst()
                            .orElse(choices.isEmpty() ? null : choices.getFirst()));
            if (selected == null) return new Vendors(choices, null, List.of(), List.of(), List.of());
            try (var speakers = connection.prepareStatement("""
                         SELECT s.name, b.session_time, b.topic, b.agreed_fee FROM aura_events.event_speaker b
                         JOIN aura_events.speaker s USING (speaker_id) WHERE b.event_id = ? ORDER BY b.session_time, b.speaker_id
                         """);
                 var djs = connection.prepareStatement("""
                         SELECT d.full_name, b.performance_start, b.performance_end, b.agreed_cost FROM aura_events.event_dj b
                         JOIN aura_events.dj d USING (dj_id) WHERE b.event_id = ? ORDER BY b.performance_start, b.dj_id
                         """);
                 var food = connection.prepareStatement("""
                         SELECT f.menu_name, b.serving_time, b.servings_count, b.agreed_unit_cost,
                                b.servings_count * b.agreed_unit_cost FROM aura_events.event_food b
                         JOIN aura_events.food f USING (food_id) WHERE b.event_id = ? ORDER BY b.serving_time, b.food_id
                         """)) {
                speakers.setInt(1, selected.id());
                djs.setInt(1, selected.id());
                food.setInt(1, selected.id());
                return new Vendors(choices, selected,
                        collect(speakers, r -> new SpeakerCost(r.getString(1), r.getObject(2, LocalTime.class), r.getString(3), r.getBigDecimal(4))),
                        collect(djs, r -> new DjCost(r.getString(1), r.getObject(2, LocalTime.class), r.getObject(3, LocalTime.class), r.getBigDecimal(4))),
                        collect(food, r -> new FoodCost(r.getString(1), r.getObject(2, LocalTime.class), r.getInt(3), r.getBigDecimal(4), r.getBigDecimal(5))));
            }
        });
    }

    public Sales loadTicketRevenue(User actor, Integer eventId, LocalDate from, LocalDate to) throws SQLException {
        return read(actor, Role.ACCOUNTANT, connection -> {
            try (var statement = connection.prepareStatement("""
                    SELECT t.event_id, e.title, t.ticket_type, t.payment_method, COUNT(*),
                           COUNT(*) FILTER (WHERE a.is_attended), SUM(t.price)
                    FROM aura_events.ticket t JOIN aura_events.event e USING (event_id)
                    JOIN aura_events.vw_ticket_attendance a USING (ticket_id)
                    WHERE t.event_id = COALESCE(?, t.event_id)
                      AND t.sale_timestamp >= COALESCE(?, t.sale_timestamp)
                      AND t.sale_timestamp < COALESCE(?, 'infinity'::timestamp)
                    GROUP BY t.event_id, e.title, t.ticket_type, t.payment_method
                    ORDER BY t.event_id, t.ticket_type, t.payment_method
                    """)) {
                statement.setObject(1, eventId, java.sql.Types.INTEGER);
                statement.setObject(2, from == null ? null : from.atStartOfDay(), java.sql.Types.TIMESTAMP);
                statement.setObject(3, to == null ? null : to.plusDays(1).atStartOfDay(), java.sql.Types.TIMESTAMP);
                return new Sales(choices(connection), collect(statement, r -> new SalesGroup(r.getInt(1), r.getString(2),
                        r.getString(3), r.getString(4), r.getLong(5), r.getLong(6), r.getBigDecimal(7))));
            }
        });
    }

    public static BigDecimal validatePayment(Preview preview, BigDecimal amount) {
        if (!"Confirmed".equals(preview.status()) && !"Completed".equals(preview.status())) {
            throw new IllegalArgumentException("Payments are allowed only for Confirmed or Completed events.");
        }
        SchemaValidation.money(amount);
        if (amount.signum() <= 0) throw new IllegalArgumentException("Enter a positive payment amount.");
        var remaining = preview.budget().subtract(preview.paid());
        if (amount.compareTo(remaining) > 0) {
            throw new IllegalArgumentException("Payment exceeds the remaining payable amount (" + Money.format(remaining) + ").");
        }
        return preview.paid().add(amount);
    }

    public static final class StalePayment extends IllegalArgumentException {
        private StalePayment() { super("Event details changed. Review the refreshed values and confirm again."); }
    }

    public static final class UncertainPayment extends SQLException {
        private UncertainPayment() { super("The payment outcome could not be confirmed."); }
    }

    public Payment recordClientPayment(User actor, Preview preview, BigDecimal additionalAmount) throws SQLException {
        Payment result = null;
        boolean committed = false;
        try (var connection = connections.open()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                UserDAO.verifyCurrent(connection, actor, Role.ACCOUNTANT);
                var current = lockEvent(connection, preview.eventId());
                if (current.clientId() != preview.clientId() || !current.client().equals(preview.client())
                        || !current.title().equals(preview.title()) || !current.status().equals(preview.status())
                        || current.budget().compareTo(preview.budget()) != 0 || current.paid().compareTo(preview.paid()) != 0) {
                    throw new StalePayment();
                }
                BigDecimal paid = validatePayment(current, additionalAmount);
                try (var statement = connection.prepareStatement("""
                        UPDATE aura_events.event SET client_paid_amount = ?
                        WHERE event_id = ? RETURNING event_id
                        """)) {
                    statement.setBigDecimal(1, paid);
                    statement.setInt(2, current.eventId());
                    try (var rows = statement.executeQuery()) {
                        if (!rows.next() || rows.getInt(1) != current.eventId() || rows.next()) {
                            throw new SQLException("Could not verify the payment update.");
                        }
                    }
                }
                try (var statement = connection.prepareStatement("""
                        SELECT payment_status FROM aura_events.vw_event_payment_status WHERE event_id = ?
                        """)) {
                    statement.setInt(1, current.eventId());
                    try (var rows = statement.executeQuery()) {
                        if (!rows.next()) throw new SQLException("Could not verify the payment status.");
                        result = new Payment(paid, rows.getString(1));
                    }
                }
                try {
                    connection.commit();
                    committed = true;
                } catch (SQLException failure) {
                    String state = failure.getSQLState();
                    if (state == null || state.startsWith("08") || state.equals("40003") || state.startsWith("57")) {
                        throw new UncertainPayment();
                    }
                    throw failure;
                }
            } catch (SQLException | RuntimeException failure) {
                try { connection.rollback(); } catch (SQLException rollback) { failure.addSuppressed(rollback); }
                throw failure;
            }
        } catch (SQLException failure) {
            if (!committed) throw failure;
            // A close failure after commit cannot undo the confirmed payment.
        }
        return result;
    }

    private static Preview lockEvent(Connection connection, int eventId) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT e.client_id, c.client_name, e.title, e.status, e.budget, e.client_paid_amount
                FROM aura_events.event e JOIN aura_events.client c USING (client_id)
                WHERE e.event_id = ? FOR UPDATE OF e FOR SHARE OF c
                """)) {
            statement.setInt(1, eventId);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new StalePayment();
                return new Preview(eventId, rows.getInt(1), rows.getString(2), rows.getString(3), rows.getString(4),
                        rows.getBigDecimal(5), rows.getBigDecimal(6));
            }
        }
    }

    private static List<Choice> choices(Connection connection) throws SQLException {
        try (var statement = connection.prepareStatement(CHOICES)) {
            return collect(statement, r -> new Choice(r.getInt(1), r.getString(2), r.getBoolean(3)));
        }
    }

    private static <T> List<T> collect(PreparedStatement statement, Mapper<T> mapper) throws SQLException {
        try (var rows = statement.executeQuery()) {
            var values = new ArrayList<T>();
            while (rows.next()) values.add(mapper.map(rows));
            return List.copyOf(values);
        }
    }

    private <T> T read(User actor, Role role, Query<T> query) throws SQLException {
        try (var connection = connections.open()) {
            connection.setReadOnly(true);
            connection.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connection.setAutoCommit(false);
            UserDAO.verifyCurrent(connection, actor, role);
            T result = query.run(connection);
            connection.commit();
            return result;
        }
    }

    interface Connections { Connection open() throws SQLException; }

    private interface Query<T> { T run(Connection connection) throws SQLException; }
    private interface Mapper<T> { T map(ResultSet rows) throws SQLException; }
}
