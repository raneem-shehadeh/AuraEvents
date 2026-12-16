package org.example.event.dao;

import org.example.event.model.Role;
import org.example.event.model.Ticket;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;
import org.example.event.util.SchemaValidation;
import org.example.event.util.TicketBarcodes;
import org.postgresql.util.PSQLException;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

public final class TicketDAO {
    public record SaleEvent(int id, String title, LocalDate date, LocalTime start, LocalTime end,
                            String venue, int capacity, long sold, String status) {
        @Override public String toString() { return title; }
    }

    public record Draft(int eventId, String buyer, String phone, String type, BigDecimal price, String payment) {
        public Draft {
            if (eventId <= 0) throw new IllegalArgumentException("Choose an eligible confirmed event.");
            buyer = SchemaValidation.required(buyer, "Buyer name");
            phone = SchemaValidation.phone(phone);
            SchemaValidation.money(price);
            if (type == null || payment == null || !List.of("Regular", "VIP", "Student").contains(type)
                    || !List.of("Cash", "POS", "Cheque").contains(payment)) {
                throw new IllegalArgumentException("Choose a valid ticket type and payment method.");
            }
        }
    }

    public record GateTicket(Ticket ticket, String event, String venue, LocalDate date, LocalTime start,
                             LocalTime end, boolean canConfirm) {}
    public record SaleRow(Ticket ticket, String event) {}
    public record Summary(long tickets, BigDecimal amount, long attended) {}
    public record SalesSnapshot(List<SaleRow> rows, Summary summary, LocalDate today) {}

    public static final class UncertainSale extends SQLException {
        private final Ticket attempted;

        private UncertainSale(Ticket attempted) {
            super("The sale outcome could not be confirmed. Check the attempted barcode before submitting again.", "08007");
            this.attempted = attempted;
        }

        public Ticket attempted() { return attempted; }
    }

    private record Scheduled(int venue, LocalDate date, LocalTime start, LocalTime end, String status) {
        LocalDateTime startsAt() { return date.atTime(start); }
        LocalDateTime endsAt() { return date.atTime(end); }
    }

    private static final String CLOCK = "clock_timestamp() AT TIME ZONE 'Asia/Gaza'";
    private static final String COLUMNS = "ticket_id,event_id,sold_by_user_id,ticket_barcode,ticket_type,price,"
            + "buyer_name,buyer_phone,payment_method,sale_timestamp,check_in_time";
    private static final String JOINED_COLUMNS = "t." + COLUMNS.replace(",", ",t.");
    private final Supplier<String> barcodes;
    private final SaleConnection saleConnection;

    @FunctionalInterface
    interface SaleConnection { Connection open() throws SQLException; }

    public TicketDAO() { this(TicketBarcodes::generate, DatabaseConnection::open); }

    TicketDAO(Supplier<String> barcodes, SaleConnection saleConnection) {
        this.barcodes = barcodes;
        this.saleConnection = saleConnection;
    }

    public List<SaleEvent> listSaleEvents(User actor) throws SQLException {
        try (var connection = read(actor);
             var statement = connection.prepareStatement("""
                     SELECT e.event_id,e.title,e.event_date,e.start_time,e.end_time,v.venue_name,
                            v.capacity,count(t.ticket_id) AS sold,e.status
                     FROM aura_events.event e
                     JOIN aura_events.venue v ON v.venue_id=e.venue_id
                     LEFT JOIN aura_events.ticket t ON t.event_id=e.event_id
                     WHERE e.status='Confirmed' AND e.event_date+e.end_time>?
                     GROUP BY e.event_id,v.venue_id ORDER BY e.event_date,e.start_time,e.event_id
                     """)) {
            statement.setObject(1, now(connection));
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<SaleEvent>();
                while (rows.next()) result.add(new SaleEvent(rows.getInt(1), rows.getString(2),
                        rows.getObject(3, LocalDate.class), rows.getObject(4, LocalTime.class),
                        rows.getObject(5, LocalTime.class), rows.getString(6), rows.getInt(7),
                        rows.getLong(8), rows.getString(9)));
                return result;
            }
        }
    }

    public Ticket sell(User actor, Draft draft) throws SQLException {
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                return issue(actor, draft, SchemaValidation.barcode(barcodes.get()));
            } catch (PSQLException failure) {
                var error = failure.getServerErrorMessage();
                if (!"23505".equals(failure.getSQLState()) || error == null
                        || !"ticket_ticket_barcode_key".equals(error.getConstraint())
                        || failure.getSuppressed().length != 0) throw failure;
            }
        }
        throw new IllegalArgumentException("A unique barcode could not be issued. Try again.");
    }

    private Ticket issue(User actor, Draft draft, String barcode) throws SQLException {
        Ticket committed = null;
        try (var connection = saleConnection.open()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            Ticket attempted;
            try {
                UserDAO.verifyCurrent(connection, actor, Role.EMPLOYEE);
                var event = lockEvent(connection, draft.eventId());
                int capacity = lockCapacity(connection, event.venue());
                LocalDateTime soldAt = now(connection);
                if (!"Confirmed".equals(event.status()) || !soldAt.isBefore(event.endsAt())) {
                    throw new IllegalArgumentException("Choose an eligible confirmed event whose sales have not ended.");
                }
                try (var count = connection.prepareStatement("SELECT count(*) FROM aura_events.ticket WHERE event_id=?")) {
                    count.setInt(1, draft.eventId());
                    try (var rows = count.executeQuery()) {
                        if (!rows.next()) throw new SQLException("Could not verify ticket capacity.");
                        if (rows.getLong(1) >= capacity) throw new IllegalArgumentException("This event is sold out.");
                    }
                }
                try (var statement = connection.prepareStatement("""
                        INSERT INTO aura_events.ticket (event_id,sold_by_user_id,ticket_barcode,ticket_type,price,
                                                        buyer_name,buyer_phone,payment_method,sale_timestamp)
                        VALUES (?,?,?,?,?,?,?,?,?) RETURNING
                        """ + COLUMNS)) {
                    statement.setInt(1, draft.eventId());
                    statement.setInt(2, actor.employeeKey());
                    statement.setString(3, barcode);
                    statement.setString(4, draft.type());
                    statement.setBigDecimal(5, draft.price());
                    statement.setString(6, draft.buyer());
                    statement.setString(7, draft.phone());
                    statement.setString(8, draft.payment());
                    statement.setObject(9, soldAt);
                    attempted = oneTicket(statement);
                }
            } catch (SQLException | RuntimeException failure) {
                rollback(connection, failure);
                throw failure;
            }
            try {
                connection.commit();
                committed = attempted;
            } catch (SQLException unknown) {
                // A lost commit response cannot establish whether the server committed.
                throw new UncertainSale(attempted);
            }
        } catch (SQLException failure) {
            if (committed == null) throw failure;
        }
        return committed;
    }

    public Ticket reconcile(User actor, Ticket attempted) throws SQLException {
        try (var connection = read(actor);
             var statement = connection.prepareStatement("SELECT " + COLUMNS
                     + " FROM aura_events.ticket WHERE ticket_barcode=? AND sold_by_user_id=?")) {
            statement.setString(1, attempted.barcode());
            statement.setInt(2, actor.employeeKey());
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) return null;
                var persisted = ticket(rows);
                return sameSale(attempted, persisted) ? persisted : null;
            }
        }
    }

    static boolean sameSale(Ticket first, Ticket second) {
        return first.ticketId() == second.ticketId() && first.eventKey().equals(second.eventKey())
                && first.seller().equals(second.seller()) && first.barcode().equals(second.barcode())
                && first.type().equals(second.type()) && first.price().compareTo(second.price()) == 0
                && first.buyer().equals(second.buyer()) && first.phone().equals(second.phone())
                && first.payment().equals(second.payment()) && first.soldAt().equals(second.soldAt());
    }

    public GateTicket findForCheckIn(User actor, String barcode) throws SQLException {
        try (var connection = read(actor)) {
            if (barcode == null || barcode.isBlank()) return null;
            var time = now(connection);
            try (var statement = connection.prepareStatement("SELECT " + JOINED_COLUMNS + """
                    ,e.title,e.event_date,e.start_time,e.end_time,v.venue_name,a.is_attended
                    FROM aura_events.ticket t JOIN aura_events.event e ON e.event_id=t.event_id
                    JOIN aura_events.venue v ON v.venue_id=e.venue_id
                    JOIN aura_events.vw_ticket_attendance a ON a.ticket_id=t.ticket_id
                    WHERE t.ticket_barcode=? AND e.status='Confirmed'
                    AND e.event_date+e.start_time<=? AND e.event_date+e.end_time>?
                    """)) {
                statement.setString(1, SchemaValidation.barcode(barcode));
                statement.setObject(2, time);
                statement.setObject(3, time);
                try (var rows = statement.executeQuery()) {
                    if (!rows.next()) return null;
                    Ticket found = ticket(rows);
                    return new GateTicket(found, rows.getString("title"), rows.getString("venue_name"),
                            rows.getObject("event_date", LocalDate.class), rows.getObject("start_time", LocalTime.class),
                            rows.getObject("end_time", LocalTime.class),
                            !rows.getBoolean("is_attended") && !time.isBefore(found.soldAt()));
                }
            }
        }
    }

    public Ticket checkIn(User actor, int ticketId, int eventId, String barcode) throws SQLException {
        String normalized = SchemaValidation.barcode(barcode);
        try (var connection = DatabaseConnection.open()) {
            connection.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            connection.setAutoCommit(false);
            try {
                UserDAO.verifyCurrent(connection, actor, Role.EMPLOYEE);
                var event = lockEvent(connection, eventId);
                Ticket current;
                try (var statement = connection.prepareStatement("SELECT " + COLUMNS + " " + """
                        FROM aura_events.ticket WHERE ticket_id=? AND event_id=? AND ticket_barcode=? FOR UPDATE
                        """)) {
                    bindLookup(statement, 1, ticketId, eventId, normalized);
                    try (var rows = statement.executeQuery()) {
                        if (!rows.next()) throw new IllegalArgumentException("The ticket or event changed. Search again.");
                        current = ticket(rows);
                    }
                }
                var time = now(connection);
                if (current.isAttended()) throw new IllegalArgumentException("Ticket already checked in.");
                if (!"Confirmed".equals(event.status()) || time.isBefore(event.startsAt())
                        || !time.isBefore(event.endsAt()) || time.isBefore(current.soldAt())) {
                    throw new IllegalArgumentException("Check-in must be within the event schedule and at or after sale.");
                }
                Ticket checked;
                try (var statement = connection.prepareStatement("""
                        UPDATE aura_events.ticket SET check_in_time=?
                        WHERE ticket_id=? AND event_id=? AND ticket_barcode=?
                          AND check_in_time IS NULL AND sale_timestamp<=?
                        RETURNING
                        """ + COLUMNS)) {
                    statement.setObject(1, time);
                    bindLookup(statement, 2, ticketId, eventId, normalized);
                    statement.setObject(5, time);
                    checked = oneTicket(statement);
                }
                connection.commit();
                return checked;
            } catch (SQLException | RuntimeException failure) {
                rollback(connection, failure);
                throw failure;
            }
        }
    }

    public record TicketDetails(String barcode, String buyer, String type, BigDecimal price, String payment,
                                LocalDateTime soldAt, LocalDateTime checkedAt, String event, LocalDate date,
                                LocalTime start, LocalTime end, String venue, String address, String admissionStatus) {}

    public TicketDetails ownTicketDetails(User actor, int ticketId) throws SQLException {
        try (var connection = read(actor);
             var statement = connection.prepareStatement("""
                     SELECT t.ticket_barcode, t.buyer_name, t.ticket_type, t.price, t.payment_method,
                            t.sale_timestamp, t.check_in_time, e.title, e.event_date, e.start_time, e.end_time,
                            v.venue_name, v.address,
                            CASE WHEN e.status <> 'Confirmed' THEN e.status
                                 WHEN e.event_date + e.end_time <= %s THEN 'Event ended'
                                 ELSE 'Confirmed'
                            END AS admission_status
                     FROM aura_events.ticket t
                     JOIN aura_events.event e ON e.event_id = t.event_id
                     JOIN aura_events.venue v ON v.venue_id = e.venue_id
                     WHERE t.ticket_id = ? AND t.sold_by_user_id = ?
                     """.formatted(CLOCK))) {
            statement.setInt(1, ticketId);
            statement.setInt(2, actor.employeeKey());
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("This ticket is unavailable in your sales.");
                return new TicketDetails(rows.getString("ticket_barcode"), rows.getString("buyer_name"),
                        rows.getString("ticket_type"), rows.getBigDecimal("price"), rows.getString("payment_method"),
                        rows.getObject("sale_timestamp", LocalDateTime.class),
                        rows.getObject("check_in_time", LocalDateTime.class), rows.getString("title"),
                        rows.getObject("event_date", LocalDate.class), rows.getObject("start_time", LocalTime.class),
                        rows.getObject("end_time", LocalTime.class), rows.getString("venue_name"), rows.getString("address"),
                        rows.getString("admission_status"));
            }
        }
    }

    public List<SaleRow> listOwnSales(User actor) throws SQLException {
        try (var connection = read(actor)) { return ownRows(connection, actor.employeeKey()); }
    }

    public Summary summarizeOwnSales(User actor) throws SQLException {
        try (var connection = read(actor)) { return summarize(connection, actor.employeeKey()); }
    }

    public SalesSnapshot salesSnapshot(User actor) throws SQLException {
        try (var connection = read(actor)) {
            return new SalesSnapshot(ownRows(connection, actor.employeeKey()), summarize(connection, actor.employeeKey()),
                    now(connection).toLocalDate());
        }
    }

    private static List<SaleRow> ownRows(Connection connection, int seller) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT " + JOINED_COLUMNS + """
                ,e.title FROM aura_events.ticket t JOIN aura_events.event e ON e.event_id=t.event_id
                WHERE t.sold_by_user_id=? ORDER BY t.sale_timestamp DESC,t.ticket_id DESC
                """)) {
            statement.setInt(1, seller);
            try (var rows = statement.executeQuery()) {
                var result = new ArrayList<SaleRow>();
                while (rows.next()) result.add(new SaleRow(ticket(rows), rows.getString("title")));
                return result;
            }
        }
    }

    private static Summary summarize(Connection connection, int seller) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT count(*),coalesce(sum(t.price),0),count(*) FILTER (WHERE a.is_attended)
                FROM aura_events.ticket t JOIN aura_events.vw_ticket_attendance a ON a.ticket_id=t.ticket_id
                WHERE t.sold_by_user_id=?
                """)) {
            statement.setInt(1, seller);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new SQLException("Could not load sales summary.");
                return new Summary(rows.getLong(1), rows.getBigDecimal(2), rows.getLong(3));
            }
        }
    }

    private static Connection read(User actor) throws SQLException {
        var connection = EventDAO.readConnection();
        try {
            UserDAO.verifyCurrent(connection, actor, Role.EMPLOYEE);
            return connection;
        } catch (SQLException | RuntimeException failure) {
            try { connection.close(); } catch (SQLException close) { failure.addSuppressed(close); }
            throw failure;
        }
    }

    private static LocalDateTime now(Connection connection) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT " + CLOCK); var rows = statement.executeQuery()) {
            if (!rows.next()) throw new SQLException("Could not read the operational clock.");
            return rows.getObject(1, LocalDateTime.class);
        }
    }

    private static Scheduled lockEvent(Connection connection, int id) throws SQLException {
        try (var statement = connection.prepareStatement("""
                SELECT venue_id,event_date,start_time,end_time,status FROM aura_events.event
                WHERE event_id=? FOR NO KEY UPDATE
                """)) {
            statement.setInt(1, id);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("This event is no longer available.");
                return new Scheduled(rows.getInt(1), rows.getObject(2, LocalDate.class),
                        rows.getObject(3, LocalTime.class), rows.getObject(4, LocalTime.class), rows.getString(5));
            }
        }
    }

    private static int lockCapacity(Connection connection, int venue) throws SQLException {
        try (var statement = connection.prepareStatement("SELECT capacity FROM aura_events.venue WHERE venue_id=? FOR NO KEY UPDATE")) {
            statement.setInt(1, venue);
            try (var rows = statement.executeQuery()) {
                if (!rows.next()) throw new IllegalArgumentException("The event venue is no longer available.");
                return rows.getInt(1);
            }
        }
    }

    private static void bindLookup(PreparedStatement statement, int start, int ticketId, int eventId, String barcode)
            throws SQLException {
        statement.setInt(start, ticketId);
        statement.setInt(start + 1, eventId);
        statement.setString(start + 2, barcode);
    }

    private static Ticket oneTicket(PreparedStatement statement) throws SQLException {
        try (var rows = statement.executeQuery()) {
            if (!rows.next()) throw new IllegalArgumentException("The ticket changed. Refresh and try again.");
            Ticket result = ticket(rows);
            if (rows.next()) throw new SQLException("Unexpected ticket row count.");
            return result;
        }
    }

    private static Ticket ticket(ResultSet rows) throws SQLException {
        return new Ticket(rows.getInt("ticket_id"), rows.getString("ticket_barcode"), rows.getInt("event_id"),
                rows.getInt("sold_by_user_id"), rows.getString("buyer_name"), rows.getString("buyer_phone"),
                rows.getString("ticket_type"), rows.getBigDecimal("price"), rows.getString("payment_method"),
                rows.getObject("sale_timestamp", LocalDateTime.class), rows.getObject("check_in_time", LocalDateTime.class));
    }

    private static void rollback(Connection connection, Throwable failure) {
        try { connection.rollback(); } catch (SQLException rollback) { failure.addSuppressed(rollback); }
    }
}
