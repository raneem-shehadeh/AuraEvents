package org.example.event.dao;

import org.example.event.model.Event;
import org.example.event.model.FinanceSnapshot;
import org.example.event.model.Role;
import org.example.event.model.User;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class DashboardDAO {
    private static final String BOOKINGS = """
            SELECT e.event_id FROM aura_events.event e
            WHERE e.organizer_id = ? AND (
                EXISTS (SELECT 1 FROM aura_events.event_speaker s WHERE s.event_id = e.event_id)
                OR EXISTS (SELECT 1 FROM aura_events.event_dj d WHERE d.event_id = e.event_id)
                OR EXISTS (SELECT 1 FROM aura_events.event_food f WHERE f.event_id = e.event_id))
            """;
    private static final String EMPLOYEE_ELIGIBLE = " WHERE e.status = 'Confirmed' AND e.event_date + e.end_time > ?";

    public record Manager(LocalDate today, List<Event> events, long activeStaff, List<FinanceSnapshot.Row> finance) {
        public Manager { events = List.copyOf(events); finance = List.copyOf(finance); }
    }
    public record Attendance(long sold, long attended) {
        public static final Attendance EMPTY = new Attendance(0, 0);
    }
    public record Sales(long count, BigDecimal revenue, Map<String, Long> types) {
        public Sales { types = Map.copyOf(types); }
    }
    public record Employee(LocalDate today, List<EventDAO.Row> eligible, Map<Integer, Attendance> attendance,
                           Sales personalToday, long checkedInToday) {
        public Employee { eligible = List.copyOf(eligible); attendance = Map.copyOf(attendance); }
    }
    public record Organizer(LocalDate today, List<EventDAO.Row> owned, Set<Integer> booked) {
        public Organizer { owned = List.copyOf(owned); booked = Set.copyOf(booked); }
    }
    public record Accountant(LocalDate today, List<FinanceSnapshot.Row> finance) {
        public Accountant { finance = List.copyOf(finance); }
    }

    public Manager loadManagerDashboard(User actor) throws SQLException {
        try (var connection = EventDAO.readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.MANAGER);
            var today = clock(connection).toLocalDate();
            try (var events = connection.prepareStatement(EventDAO.PROJECTION + EventDAO.ORDER);
                 var count = connection.prepareStatement("""
                         SELECT COUNT(*) FROM aura_events."user" WHERE is_active AND role <> 'Manager'
                         """);
                 var rows = count.executeQuery()) {
                rows.next();
                return new Manager(today, EventDAO.readRows(events).stream().map(EventDAO.Row::event).toList(),
                        rows.getLong(1), FinanceDAO.eventRows(connection));
            }
        }
    }

    public Employee loadEmployeeDashboard(User actor) throws SQLException {
        try (var connection = EventDAO.readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.EMPLOYEE);
            LocalDateTime now = clock(connection);
            LocalDate today = now.toLocalDate();
            var dayStart = today.atStartOfDay();
            var nextDay = dayStart.plusDays(1);
            List<EventDAO.Row> eligible;
            try (var events = connection.prepareStatement(EventDAO.PROJECTION + EMPLOYEE_ELIGIBLE + EventDAO.ORDER)) {
                events.setObject(1, now);
                eligible = EventDAO.readRows(events);
            }
            var attendance = new HashMap<Integer, Attendance>();
            try (var statement = connection.prepareStatement("""
                    SELECT e.event_id, COUNT(t.ticket_id), COUNT(t.ticket_id) FILTER (WHERE a.is_attended)
                    FROM aura_events.event e
                    LEFT JOIN aura_events.ticket t USING (event_id)
                    LEFT JOIN aura_events.vw_ticket_attendance a USING (ticket_id)
                    """ + EMPLOYEE_ELIGIBLE + " GROUP BY e.event_id")) {
                statement.setObject(1, now);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) attendance.put(rows.getInt(1), new Attendance(rows.getLong(2), rows.getLong(3)));
                }
            }
            var types = new HashMap<String, Long>();
            long sold = 0;
            BigDecimal revenue = BigDecimal.ZERO;
            try (var statement = connection.prepareStatement("""
                    SELECT ticket_type, COUNT(*), SUM(price) FROM aura_events.ticket
                    WHERE sold_by_user_id = ? AND sale_timestamp >= ? AND sale_timestamp < ?
                    GROUP BY ticket_type
                    """)) {
                statement.setInt(1, actor.employeeKey());
                statement.setObject(2, dayStart);
                statement.setObject(3, nextDay);
                try (var rows = statement.executeQuery()) {
                    while (rows.next()) {
                        long count = rows.getLong(2);
                        types.put(rows.getString(1), count);
                        sold += count;
                        revenue = revenue.add(rows.getBigDecimal(3));
                    }
                }
            }
            try (var statement = connection.prepareStatement("""
                    SELECT COUNT(*) FROM aura_events.ticket WHERE check_in_time >= ? AND check_in_time < ?
                    """)) {
                statement.setObject(1, dayStart);
                statement.setObject(2, nextDay);
                try (var rows = statement.executeQuery()) {
                    rows.next();
                    return new Employee(today, eligible, attendance, new Sales(sold, revenue, types), rows.getLong(1));
                }
            }
        }
    }

    public Organizer loadOrganizerDashboard(User actor) throws SQLException {
        try (var connection = EventDAO.readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.ORGANIZER);
            var today = clock(connection).toLocalDate();
            try (var events = connection.prepareStatement(EventDAO.PROJECTION
                    + " WHERE e.organizer_id = ? ORDER BY e.event_date, e.title, e.event_id");
                 var bookings = connection.prepareStatement(BOOKINGS)) {
                events.setInt(1, actor.employeeKey());
                bookings.setInt(1, actor.employeeKey());
                var booked = new HashSet<Integer>();
                try (var rows = bookings.executeQuery()) {
                    while (rows.next()) booked.add(rows.getInt(1));
                }
                return new Organizer(today, EventDAO.readRows(events), booked);
            }
        }
    }

    public Accountant loadAccountantDashboard(User actor) throws SQLException {
        try (var connection = EventDAO.readConnection()) {
            UserDAO.verifyCurrent(connection, actor, Role.ACCOUNTANT);
            return new Accountant(clock(connection).toLocalDate(), FinanceDAO.eventRows(connection));
        }
    }

    private static LocalDateTime clock(Connection connection) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT clock_timestamp() AT TIME ZONE 'Asia/Gaza'");
             var rows = statement.executeQuery()) {
            rows.next();
            return rows.getObject(1, LocalDateTime.class);
        }
    }
}
