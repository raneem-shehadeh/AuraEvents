package org.example.event.dao;

import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JRParameter;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperReport;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.DatabaseConnection;
import org.example.event.util.Navigation;

import java.io.IOException;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ManagerReportDAO {
    public record EventChoice(int id, String title) {
        @Override public String toString() { return id == 0 ? title : title + " (#" + id + ")"; }
    }

    public List<EventChoice> eventChoices(User manager) throws SQLException {
        return filterChoices(manager, "EVENT_ID");
    }

    public List<EventChoice> filterChoices(User manager, String parameter) throws SQLException {
        String sql = switch (parameter) {
            case "EMPLOYEE_ID" -> "SELECT u.user_id, concat(u.first_name, ' ', u.last_name) FROM aura_events.\"user\" u "
                    + "WHERE u.role='Employee' OR EXISTS (SELECT 1 FROM aura_events.ticket t WHERE t.sold_by_user_id=u.user_id) ORDER BY 2,1";
            case "VENUE_ID" -> "SELECT venue_id, venue_name FROM aura_events.venue ORDER BY venue_name,venue_id";
            case "CLIENT_ID" -> "SELECT client_id, client_name FROM aura_events.client ORDER BY client_name,client_id";
            case "EVENT_ID" -> "SELECT event_id, title FROM aura_events.event ORDER BY title,event_id";
            default -> throw new IllegalArgumentException("Unknown report filter.");
        };
        try (var connection = DatabaseConnection.open()) {
            connection.setReadOnly(true);
            UserDAO.verifyCurrent(connection, manager, Role.MANAGER);
            try (var statement = connection.prepareStatement(sql);
                 var rows = statement.executeQuery()) {
                var choices = new ArrayList<EventChoice>();
                while (rows.next()) choices.add(new EventChoice(rows.getInt(1), rows.getString(2)));
                return choices;
            }
        }
    }

    public JasperPrint generate(User manager, String template, Map<String, Object> filters)
            throws SQLException, IOException {
        try (var source = ManagerReportDAO.class.getResourceAsStream("/reports/" + template)) {
            if (source == null) throw new IllegalArgumentException("The report template is unavailable.");
            var parameters = new HashMap<>(filters);
            parameters.put(JRParameter.REPORT_LOCALE, Locale.ENGLISH);
            parameters.put("REPORT_LOGO", Navigation.resource("images/signin-images/aura-logo.png"));
            JasperReport report;
            try {
                report = JasperCompileManager.compileReport(source);
            } catch (JRException failure) {
                throw new IllegalArgumentException("The report template could not be compiled.", failure);
            }
            try (var connection = DatabaseConnection.open()) {
                connection.setReadOnly(true);
                connection.setTransactionIsolation(java.sql.Connection.TRANSACTION_REPEATABLE_READ);
                connection.setAutoCommit(false);
                UserDAO.verifyCurrent(connection, manager, Role.MANAGER);
                try {
                    return JasperFillManager.fillReport(report, parameters, connection);
                } catch (JRException failure) {
                    throw new IllegalArgumentException("The report could not be generated. Check the database connection and try again.", failure);
                }
            }
        }
    }
}
