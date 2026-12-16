package org.example.event.controller.manager;

import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.SVGPath;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.controller.shared.ReportPreview;
import org.example.event.dao.ManagerReportDAO;
import org.example.event.dao.ManagerReportDAO.EventChoice;
import org.example.event.util.Navigation;

import java.sql.Date;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;

public final class ReportsController {
    private record Report(String title, String description, String template) {
        String filter() {
            return switch (template) {
                case "EmployeeSalesPerformanceReport.jrxml" -> "EMPLOYEE_ID";
                case "VenueUtilizationReport.jrxml" -> "VENUE_ID";
                case "ClientOutstandingBalancesReport.jrxml" -> "CLIENT_ID";
                default -> "EVENT_ID";
            };
        }

        String entity() {
            return switch (filter()) {
                case "EMPLOYEE_ID" -> "Employee";
                case "VENUE_ID" -> "Venue";
                case "CLIENT_ID" -> "Client";
                default -> "Event";
            };
        }

        boolean saleDates() { return template.equals(TICKET_REPORT) || filter().equals("EMPLOYEE_ID"); }
    }

    private static final String TICKET_REPORT = "TicketSalesAttendanceReport.jrxml";

    private static final List<Report> REPORTS = List.of(
            new Report("Event Financial Report", "Review event budgets, client payments, revenue, expenses, and profit.",
                    "EventFinancialReport.jrxml"),
            new Report("Ticket Sales & Attendance Report", "Analyze sales, ticket categories, revenue, and attendance.", TICKET_REPORT),
            new Report("Employee Sales Performance Report", "Review ticket sales by employee.", "EmployeeSalesPerformanceReport.jrxml"),
            new Report("Venue Utilization Report", "Review venue bookings and utilization.", "VenueUtilizationReport.jrxml"),
            new Report("Client Outstanding Balances Report", "Track unpaid client balances.", "ClientOutstandingBalancesReport.jrxml"),
            new Report("Event Profitability Analysis Report", "Compare profitability across events.", "EventProfitabilityAnalysisReport.jrxml"));

    @FXML private TilePane cards;
    @FXML private Label feedback;
    private final ManagerReportDAO reports = new ManagerReportDAO();
    private Navigation navigation;

    void configure(Navigation navigation) {
        this.navigation = navigation;
    }

    @FXML private void initialize() {
        cards.prefTileWidthProperty().bind(Bindings.createDoubleBinding(() -> {
            double width = cards.getWidth();
            int columns = width >= 840 ? 3 : 2;
            return Math.max(260, Math.floor((width - (columns - 1) * cards.getHgap()) / columns));
        }, cards.widthProperty()));
        for (Report report : REPORTS) cards.getChildren().add(card(report));
    }

    private VBox card(Report report) {
        SVGPath icon = new SVGPath();
        icon.setContent("M5 2 H15 L20 7 V22 H5 Z M15 2 V7 H20 M8 11 H17 M8 15 H17 M8 19 H14");
        icon.getStyleClass().add("report-card-icon");
        var iconBox = new StackPane(icon);
        iconBox.getStyleClass().add("report-card-icon-box");
        var title = new Label(report.title());
        title.setWrapText(true);
        title.setMinHeight(Region.USE_PREF_SIZE);
        title.getStyleClass().add("report-card-title");
        var description = new Label(report.description());
        description.setWrapText(true);
        description.setMinHeight(Region.USE_PREF_SIZE);
        description.getStyleClass().add("report-card-description");
        var spacer = new Region();
        VBox.setVgrow(spacer, Priority.ALWAYS);
        var generate = new Button("Generate Report");
        generate.setAccessibleText("Generate " + report.title());
        generate.getStyleClass().add("client-dialog-primary");

        generate.setOnAction(event -> loadFilters(report, generate));
        var actions = new HBox(10, generate);
        actions.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        var card = new VBox(10, iconBox, title, description, spacer, actions);
        card.setMinHeight(205);
        card.setMaxWidth(Double.MAX_VALUE);
        card.getStyleClass().addAll("dashboard-card", "report-card");
        return card;
    }

    private void loadFilters(Report report, Button generate) {
        var manager = navigation.currentUser();
        var scene = cards.getScene();
        generate.setDisable(true);
        generate.setText("Loading filters…");
        feedback.setText("");
        navigation.manage(scene, () -> reports.filterChoices(manager, report.filter()), choices -> {
            generate.setDisable(false);
            generate.setText("Generate Report");
            if (cards.getScene() == scene) showFilters(report, choices);
        }, error -> {
            generate.setDisable(false);
            generate.setText("Generate Report");
            feedback.setText(error);
        });
    }

    private void showFilters(Report report, List<EventChoice> choices) {
        boolean ticketReport = TICKET_REPORT.equals(report.template());
        var generate = new ButtonType("Generate Report", ButtonBar.ButtonData.OK_DONE);
        var reset = new ButtonType("Reset Filters", ButtonBar.ButtonData.LEFT);
        var scene = cards.getScene();
        Dialog<net.sf.jasperreports.engine.JasperPrint> dialog = ManagementDialogs.open(
                scene.getWindow(), report.title(), generate, reset, ButtonType.CANCEL);
        dialog.getDialogPane().setPrefWidth(510);
        var allEvents = new EventChoice(0, "All " + (report.entity().equals("Employee") ? "Employees" : report.entity().equals("Venue") ? "Venues" : report.entity().equals("Client") ? "Clients" : "Events"));
        var event = new ComboBox<EventChoice>();
        event.getItems().add(allEvents);
        event.getItems().addAll(choices);
        var status = new ComboBox<String>();
        status.getItems().addAll("All Statuses", "Planning", "Confirmed", "Completed", "Cancelled");
        var ticketType = new ComboBox<String>();
        ticketType.setId("reportTicketType");
        ticketType.getItems().addAll("All Types", "Regular", "VIP", "Student");
        var from = new DatePicker();
        from.setId("reportDateFrom");
        var to = new DatePicker();
        to.setId("reportDateTo");
        from.setEditable(false);
        to.setEditable(false);
        from.setPromptText("Any date");
        to.setPromptText("Any date");
        var error = new Label();
        error.setWrapText(true);
        error.getStyleClass().add("client-form-error");
        var form = ManagementDialogs.fields();
        form.getColumnConstraints().getFirst().setMinWidth(130);
        form.getColumnConstraints().getFirst().setPrefWidth(130);
        event.getStyleClass().add("report-filter-choice");
        status.getStyleClass().add("report-filter-choice");
        ticketType.getStyleClass().add("report-filter-choice");
        from.getStyleClass().add("finance-date");
        to.getStyleClass().add("finance-date");
        form.addRow(0, new Label(report.entity()), event);
        int row = 1;
        if (report.filter().equals("EVENT_ID")) form.addRow(row++, new Label("Event Status"), status);
        if (ticketReport) form.addRow(row++, new Label("Ticket Type"), ticketType);
        String dateLabel = report.saleDates() ? "Sale Date" : "Event Date";
        form.addRow(row++, new Label(dateLabel + " From"), from);
        form.addRow(row, new Label(dateLabel + " To"), to);
        for (var field : List.<Control>of(event, status, ticketType, from, to)) field.setMaxWidth(Double.MAX_VALUE);
        var loading = new Label("Generating report…");
        loading.visibleProperty().bind(dialog.getDialogPane().lookupButton(generate).disableProperty());
        loading.managedProperty().bind(loading.visibleProperty());
        dialog.getDialogPane().setContent(new VBox(10, form, loading, error));
        Runnable resetFields = () -> {
            event.setValue(allEvents);
            status.getSelectionModel().selectFirst();
            ticketType.getSelectionModel().selectFirst();
            from.setValue(null);
            to.setValue(null);
            error.setText("");
        };
        resetFields.run();
        dialog.getDialogPane().lookupButton(reset).addEventFilter(javafx.event.ActionEvent.ACTION, action -> {
            action.consume();
            resetFields.run();
        });
        ManagementDialogs.saveAsync(dialog, generate, error, scene, navigation, () -> {
            LocalDate start = from.getValue();
            LocalDate end = to.getValue();
            if (start != null && end != null && start.isAfter(end)) {
                throw new IllegalArgumentException("The start date must be on or before the end date.");
            }
            var parameters = new HashMap<String, Object>();
            if (event.getValue().id() != 0) parameters.put(report.filter(), event.getValue().id());
            if (report.filter().equals("EVENT_ID") && status.getSelectionModel().getSelectedIndex() > 0) parameters.put("EVENT_STATUS", status.getValue());
            if (ticketReport && ticketType.getSelectionModel().getSelectedIndex() > 0) {
                parameters.put("TICKET_TYPE", ticketType.getValue());
            }
            if (start != null) parameters.put(report.saleDates() ? "SALE_DATE_FROM" : "DATE_FROM", Date.valueOf(start));
            if (end != null) parameters.put(report.saleDates() ? "SALE_DATE_TO" : "DATE_TO", Date.valueOf(end));
            var manager = navigation.currentUser();
            return () -> reports.generate(manager, report.template(), parameters);
        });
        dialog.showAndWait().ifPresent(print -> ReportPreview.show(scene.getWindow(), report.title(), print));
    }
}
