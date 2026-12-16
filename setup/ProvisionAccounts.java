import org.example.event.util.DatabaseConnection;
import org.example.event.util.PasswordHashes;

import java.io.Console;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class ProvisionAccounts {
    private static final List<Account> OFFICIAL = List.of(
            new Account(1234567890, "Raneem", "Shehadeh", "raneem.shehadeh@gmail.com", "2025550112", "2023-12-14", "Manager", true),
            new Account(1234567891, "Lana", "Shouli", "lana.shouli.staff@gmail.com", "2025550141", "2026-11-24", "Employee", true),
            new Account(1234567892, "Yasmeen", "Arafat", "yasmeen.arafat@gmail.com", "2025550176", "2024-12-14", "Organizer", true),
            new Account(1234567893, "Nagham", "Dwikat", "nagham.dwikat@gmail.com", "2025550183", "2024-12-14", "Accountant", true));
    private static final List<Account> SEED = List.of(
            new Account(1000000000, "Yasmeen", "Arafat", "yasmeen.arafat@gmail.com", "0590000001", "2025-01-10", "Manager", true),
            new Account(1000000001, "Meera", "Dwikat", "meera.dwikat@gmail.com", "0590000002", "2025-02-11", "Organizer", true),
            new Account(1000000002, "Ahmad", "Khalil", "ahmad.khalil@gmail.com", "0590000003", "2025-03-12", "Employee", true),
            new Account(1000000003, "Nagham", "Dwikat", "nagham.dwikat@gmail.com", "0590000004", "2025-04-13", "Accountant", true),
            new Account(1000000004, "Mohammad", "Ali", "mohammad.ali@gmail.com", "0590000005", "2025-05-14", "Employee", true));
    private static final Map<Integer, String> ARCHIVED = Map.of(
            1000000000, "archived.user1000000000@gmail.com",
            1000000003, "archived.user1000000003@gmail.com");

    private ProvisionAccounts() {}

    public static void main(String[] args) {
        if (args.length != 1 || System.console() == null) {
            System.err.println("Run in an interactive Windows terminal: java -cp <classpath> ProvisionAccounts <database>");
            System.exit(2);
        }
        Console console = System.console();
        try (var connection = DatabaseConnection.open()) {
            boolean changed = provision(connection, args[0], role -> {
                char[] first = console.readPassword("%s application password: ", role);
                char[] second = console.readPassword("Confirm %s password: ", role);
                try {
                    if (first != null && second != null && Arrays.equals(first, second)) return first;
                    if (first != null) Arrays.fill(first, '\0');
                    throw new IllegalArgumentException("Password confirmation failed.");
                } finally {
                    if (second != null) Arrays.fill(second, '\0');
                }
            });
            console.printf(changed ? "Official accounts provisioned.%n" : "Official accounts already provisioned. No changes made.%n");
        } catch (IllegalArgumentException rejected) {
            System.err.println(rejected.getMessage());
            System.exit(1);
        } catch (SQLException failure) {
            System.err.println("Provisioning could not be confirmed. Check database access and rerun the preflight. SQL state: "
                    + failure.getSQLState());
            System.exit(1);
        }
    }

    // The caller owns the dedicated connection. The prompt is injectable for disposable verification.
    static boolean provision(Connection connection, String database, Function<String, char[]> passwords) throws SQLException {
        require(scalar(connection, "SELECT current_database()").equals(database), "The connected database does not match the command argument.");
        connection.setAutoCommit(false);
        try {
            verifySchema(connection);
            try (var statement = connection.prepareStatement("LOCK TABLE aura_events.\"user\" IN ACCESS EXCLUSIVE MODE")) {
                statement.execute();
            }
            long currentNext = nextUserId(connection);
            var accounts = readAccounts(connection);
            var byId = accounts.stream().collect(Collectors.toMap(Account::id, Function.identity()));
            long present = OFFICIAL.stream().filter(account -> byId.containsKey(account.id())).count();
            if (present > 0) {
                require(present == OFFICIAL.size(), "Only some official accounts exist. Review the database before continuing.");
                require(OFFICIAL.stream().allMatch(account -> {
                    var found = byId.get(account.id());
                    return found.role().equals(account.role()) && found.active();
                }), "An official account has an unexpected role or active status.");
                require(SEED.stream().filter(account -> ARCHIVED.containsKey(account.id())).allMatch(seed -> {
                    var found = byId.get(seed.id());
                    return found != null && !found.active() && found.role().equals(seed.role())
                            && found.email().equals(ARCHIVED.get(seed.id()));
                }), "Official IDs exist, but the approved seed archives are inconsistent.");
                require(scalar(connection, """
                        SELECT count(*) FROM aura_events."user"
                        WHERE user_id BETWEEN 1234567890 AND 1234567893
                          AND password_hash ~ '^pbkdf2-sha256:600000:[[:xdigit:]]{32}:[[:xdigit:]]{64}$'
                        """).equals("4"), "An official account has an incompatible password hash.");
                require(currentNext > accounts.getLast().id() && currentNext <= Integer.MAX_VALUE,
                        "Official accounts exist, but the next generated user ID is unsafe.");
                connection.rollback();
                return false;
            }
            require(accounts.equals(SEED), "The user records differ from the approved five-account seed. Review IDs, profiles and email conflicts.");
            require(scalar(connection, "SELECT string_agg(event_id || ':' || organizer_id, ',' ORDER BY event_id) FROM aura_events.event")
                    .equals("1:1000000001,2:1000000001,3:1000000001,4:1000000001,5:1000000001"), "Historical event ownership differs from the approved seed.");
            require(scalar(connection, "SELECT string_agg(ticket_id || ':' || sold_by_user_id, ',' ORDER BY ticket_id) FROM aura_events.ticket")
                    .equals("1:1000000002,2:1000000004,3:1000000004,4:1000000002,5:1000000004"), "Historical ticket seller attribution differs from the approved seed.");
            require(currentNext >= 1000000005, "The user identity sequence precedes the historical seed IDs.");
            long next = Math.max(currentNext, 1234567894L);
            require(next <= Integer.MAX_VALUE, "The user identity sequence has no remaining IDs.");
            for (var seed : SEED) {
                String archived = ARCHIVED.get(seed.id());
                if (archived == null) continue;
                try (var statement = connection.prepareStatement(
                        "UPDATE aura_events.\"user\" SET email=?, is_active=false WHERE user_id=? AND email=?")) {
                    statement.setString(1, archived);
                    statement.setInt(2, seed.id());
                    statement.setString(3, seed.email());
                    require(statement.executeUpdate() == 1, "A seed archive record changed.");
                }
            }
            try (var statement = connection.prepareStatement("""
                    INSERT INTO aura_events."user" (user_id,first_name,last_name,email,phone,hire_date,role,password_hash)
                    OVERRIDING SYSTEM VALUE VALUES (?,?,?,?,?,?,?,?)
                    """)) {
                for (var account : OFFICIAL) {
                    char[] password = passwords.apply(account.role());
                    statement.setInt(1, account.id());
                    statement.setString(2, account.first());
                    statement.setString(3, account.last());
                    statement.setString(4, account.email());
                    statement.setString(5, account.phone());
                    statement.setObject(6, LocalDate.parse(account.hireDate()));
                    statement.setString(7, account.role());
                    try {
                        require(password != null && hasNonWhitespace(password), "Application passwords must be nonblank.");
                        statement.setString(8, PasswordHashes.hash(password));
                    } finally {
                        if (password != null) Arrays.fill(password, '\0');
                    }
                    require(statement.executeUpdate() == 1, "An official account could not be inserted.");
                }
            }
            // RESTART is transactional. The concatenated value is a range-checked integer, never user text.
            try (var statement = connection.prepareStatement(
                    "ALTER TABLE aura_events.\"user\" ALTER COLUMN user_id RESTART WITH " + next)) {
                statement.execute();
            }
            connection.commit();
            return true;
        } catch (SQLException | RuntimeException failure) {
            try { connection.rollback(); } catch (SQLException rollback) { failure.addSuppressed(rollback); }
            throw failure;
        }
    }

    private static void verifySchema(Connection connection) throws SQLException {
        require(scalar(connection, """
                SELECT concat_ws('|',
                  (SELECT string_agg(table_name, ',' ORDER BY table_name) FROM information_schema.tables
                   WHERE table_schema='aura_events' AND table_type='BASE TABLE'),
                  (SELECT string_agg(table_name, ',' ORDER BY table_name) FROM information_schema.views
                   WHERE table_schema='aura_events'),
                  (SELECT count(*) FROM pg_constraint WHERE connamespace='aura_events'::regnamespace AND contype='p'),
                  (SELECT count(*) FROM pg_constraint WHERE connamespace='aura_events'::regnamespace AND contype='f'),
                  (SELECT count(*) FROM pg_trigger t JOIN pg_class c ON c.oid=t.tgrelid
                   WHERE c.relnamespace='aura_events'::regnamespace AND NOT t.tgisinternal AND t.tgenabled IN ('O','A')),
                  (SELECT count(*) FROM information_schema.columns WHERE table_schema='aura_events'
                   AND ((table_name='event' AND column_name='payment_status') OR (table_name='ticket' AND column_name='is_attended'))),
                  (SELECT count(*) FROM information_schema.columns WHERE table_schema='aura_events'
                   AND table_name='user' AND column_name='user_id' AND identity_generation='ALWAYS'))
                """).equals("client,dj,event,event_dj,event_food,event_speaker,food,speaker,ticket,user,venue"
                + "|vw_event_financial_summary,vw_event_payment_status,vw_ticket_attendance|11|11|13|0|1"),
                "The schema does not match the approved BCNF installation.");
    }

    private static long nextUserId(Connection connection) throws SQLException {
        require(scalar(connection, """
                SELECT count(*) FROM pg_sequences WHERE schemaname='aura_events'
                  AND sequencename='user_user_id_seq' AND increment_by=1
                  AND min_value=1 AND max_value=2147483647 AND NOT cycle AND cache_size=1
                """).equals("1"), "The user identity sequence differs from the approved definition.");
        return Long.parseLong(scalar(connection,
                "SELECT last_value + CASE WHEN is_called THEN 1 ELSE 0 END FROM aura_events.user_user_id_seq"));
    }

    private static List<Account> readAccounts(Connection connection) throws SQLException {
        var accounts = new ArrayList<Account>();
        try (var statement = connection.prepareStatement("""
                SELECT user_id,first_name,last_name,email,phone,hire_date,role,is_active
                FROM aura_events."user" ORDER BY user_id
                """); var rows = statement.executeQuery()) {
            while (rows.next()) accounts.add(new Account(rows.getInt(1), rows.getString(2), rows.getString(3),
                    rows.getString(4), rows.getString(5), rows.getString(6), rows.getString(7), rows.getBoolean(8)));
        }
        return accounts;
    }

    private static String scalar(Connection connection, String sql) throws SQLException {
        try (var statement = connection.prepareStatement(sql); var result = statement.executeQuery()) {
            return result.next() && result.getString(1) != null ? result.getString(1) : "";
        }
    }

    private static boolean hasNonWhitespace(char[] password) {
        for (char character : password) {
            if (!Character.isWhitespace(character)) return true;
        }
        return false;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalArgumentException(message);
    }

    private record Account(int id, String first, String last, String email, String phone,
                           String hireDate, String role, boolean active) {}
}
