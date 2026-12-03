package org.example.event.controller.accountant;

import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;
import javafx.util.StringConverter;
import org.example.event.controller.shared.FinanceTable;
import org.example.event.controller.shared.ReportActions;
import org.example.event.controller.shared.DashboardEventsModal;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.controller.shared.StatusBadgeCell;
import org.example.event.model.Event;
import org.example.event.model.EventDJ;
import org.example.event.model.EventFinancialSummary;
import org.example.event.model.EventFood;
import org.example.event.model.EventSpeaker;
import org.example.event.model.Ticket;
import org.example.event.util.ApplicationData;
import org.example.event.util.FinancialData;
import org.example.event.util.Money;
import org.example.event.util.SchemaValidation;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.stream.Collectors;

final class AccountantViews {
    private static final String ALL = "All";
    private static final List<String> PAYMENT_METHODS = List.of("Cash", "POS", "Cheque");
    private static final List<String> BUDGET_HEADERS = List.of("Event", "Date", "Budget", "Venue Cost",
            "Vendors Cost", "Total Expenses", "Budget Variance");
    private static final List<String> PROFIT_HEADERS = List.of("Event", "Client Paid", "Ticket Revenue",
            "Total Expenses", "Net Profit");
    private final FXMLLoader loader;
    private final ApplicationData data;

    AccountantViews(FXMLLoader loader, ApplicationData data) {
        this.loader = loader;
        this.data = data;
    }

    @SuppressWarnings("unchecked")
    <T> T get(String id) {
        return (T) Objects.requireNonNull(loader.getNamespace().get(id), id);
    }

    void dashboard(String name) {
        List<EventFinancialSummary> rows = FinancialData.summaries(data);
        FinancialData.Totals totals = FinancialData.totals(rows);
        LocalDate today = LocalDate.now();
        text("greeting", "Welcome back, " + name);
        text("today", today.format(DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH)));
        amount("totalRevenue", totals.revenue());
        amount("totalExpenses", totals.expenses());
        amount("totalProfit", totals.profit());
        amount("totalOutstanding", totals.amountDue());
        this.<Label>get("totalOutstanding").setTooltip(new javafx.scene.control.Tooltip(
                "Positive event balances only. Net remaining after overpayments: " + Money.format(totals.netRemaining())));

        var due = rows.stream().filter(row -> row.remaining().signum() > 0)
                .sorted(Comparator.comparing(row -> row.event().date())).toList();
        TableView<EventFinancialSummary> table = get("paymentsDueTable");
        if (table.getColumns().isEmpty()) paymentColumns(table);
        FinanceTable.empty(table, "No balances are due.");
        table.getItems().setAll(due.stream().limit(4).toList());
        financialDetails(table);
        Button viewAll = get("viewAll");
        viewAll.setDisable(due.isEmpty());
        viewAll.setOnAction(action -> {
            TableView<EventFinancialSummary> all = new TableView<>();
            paymentColumns(all);
            all.getItems().setAll(due);
            financialDetails(all);
            DashboardEventsModal.show(owner(viewAll), "Payments Due", all, 825);
        });

        BarChart<String, Number> chart = get("revenueExpensesChart");
        chart.getYAxis().setAutoRanging(true);
        if (chart.getXAxis() instanceof javafx.scene.chart.CategoryAxis axis) axis.setAutoRanging(true);
        var revenue = new XYChart.Series<String, Number>();
        revenue.setName("Revenue");
        var expenses = new XYChart.Series<String, Number>();
        expenses.setName("Expenses");
        for (var month : FinancialData.months(rows)) {
            String label = month.month().getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                    + " " + month.month().getYear();
            revenue.getData().add(new XYChart.Data<>(label, month.totals().revenue()));
            expenses.getData().add(new XYChart.Data<>(label, month.totals().expenses()));
        }
        chart.getData().setAll(List.of(revenue, expenses));

        var loss = rows.stream().filter(row -> row.profit().signum() < 0)
                .min(Comparator.comparing(EventFinancialSummary::profit)).orElse(null);
        text("lossEvent", loss == null ? "No loss-making events" : loss.event().name());
        text("lossProfit", loss == null ? "—" : Money.format(loss.profit()));
        var upcoming = due.stream().filter(row -> !row.event().date().isBefore(today)
                        && !row.event().date().isAfter(today.plusDays(7)) && !"Cancelled".equals(row.event().status()))
                .findFirst().orElse(null);
        text("unpaidEvent", upcoming == null ? "No payments due" : upcoming.event().name());
        text("unpaidDate", upcoming == null ? "" : EventDialogs.DATE.format(upcoming.event().date()));
        Label dueStatus = get("unpaidStatus");
        dueStatus.setVisible(upcoming != null);
        StatusBadgeCell.styleBadge(dueStatus, upcoming == null ? "" : upcoming.paymentStatus());
    }

    void budgets() {
        TableView<EventFinancialSummary> table = get("eventBudgetsTable");
        configureTable(table);
        for (int i = 0; i < BUDGET_HEADERS.size(); i++) {
            int column = i;
            FinanceTable.column(table, BUDGET_HEADERS.get(i), i == 0 ? 155 : 113, row -> budgetRow(row).get(column));
        }
        ComboBox<String> status = get("statusFilter");
        status.getItems().setAll(ALL);
        status.getItems().addAll(Event.STATUSES);
        status.setValue(ALL);
        DatePicker from = get("fromDatePicker"), to = get("toDatePicker");
        TextField search = get("titleSearchField");
        Label feedback = get("budgetFeedback");
        Button export = get("exportCsvButton");
        Runnable refresh = () -> {
            boolean valid = validDates(from, to, feedback);
            table.getItems().setAll(valid ? FinancialData.summaries(data).stream()
                    .filter(row -> matches(row.event().name(), search.getText()) || matches(row.event().id(), search.getText()))
                    .filter(row -> ALL.equals(status.getValue()) || row.event().status().equals(status.getValue()))
                    .filter(row -> FinancialData.dateMatches(row.event().date(), from.getValue(), to.getValue()))
                    .toList() : List.of());
            export.setDisable(table.getItems().isEmpty());
        };
        search.textProperty().addListener((obs, old, value) -> refresh.run());
        status.valueProperty().addListener((obs, old, value) -> refresh.run());
        watchDates(from, to, refresh);
        getReset("budgetReset", () -> { search.clear(); status.setValue(ALL); from.setValue(null); to.setValue(null); });
        export.setOnAction(e -> ReportActions.export(owner(export), "Event Budgets", "event-budgets-" + LocalDate.now() + ".csv", BUDGET_HEADERS,
                table.getItems().stream().map(AccountantViews::budgetRow).toList(), (message, error) -> message(feedback, message, error)));
        financialDetails(table);
        refresh.run();
    }

    void payments(Integer actorId) {
        TableView<EventFinancialSummary> table = get("paymentsTable");
        paymentColumns(table);
        TextField search = get("clientSearchField"), received = get("amountField");
        ComboBox<String> status = get("statusFilter");
        status.getItems().setAll(ALL, "Unpaid", "Partial", "Paid");
        status.setValue(ALL);
        Label feedback = get("paymentFeedback");
        Button record = get("recordPaymentButton");
        Runnable refresh = () -> {
            var selected = table.getSelectionModel().getSelectedItem();
            var filtered = FinancialData.summaries(data).stream()
                    .filter(row -> matches(clientName(row.event()), search.getText()) || matches(row.event().name(), search.getText()))
                    .filter(row -> ALL.equals(status.getValue()) || row.paymentStatus().equals(status.getValue())).toList();
            table.getItems().setAll(filtered);
            if (selected != null) filtered.stream().filter(row -> row.event().key().equals(selected.event().key()))
                    .findFirst().ifPresent(table.getSelectionModel()::select);
        };
        Runnable preview = () -> {
            var row = table.getSelectionModel().getSelectedItem();
            BigDecimal additional = BigDecimal.ZERO;
            boolean valid = false;
            if (!received.getText().isBlank()) {
                try {
                    additional = SchemaValidation.money(received.getText());
                    valid = additional.signum() > 0;
                    if (!valid) message(feedback, "Enter a positive payment amount.", true);
                    if (row != null) SchemaValidation.money(row.costs().clientPaid().add(additional));
                } catch (IllegalArgumentException failure) {
                    valid = false;
                    additional = BigDecimal.ZERO;
                    message(feedback, failure.getMessage(), true);
                }
            }
            field("eventField", row == null ? "" : row.event().name());
            field("clientField", row == null ? "" : clientName(row.event()));
            field("budgetField", row == null ? "" : Money.format(row.budget()));
            field("paidField", row == null ? "" : Money.format(row.costs().clientPaid()));
            field("paymentStatusField", row == null ? "" : row.event().withClientPaidAmount(row.costs().clientPaid().add(additional)).paymentStatus());
            text("remainingLabel", row == null ? "—" : Money.format(row.remaining().subtract(additional)));
            record.setDisable(row == null || !valid);
        };
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, row) -> {
            received.clear();
            message(feedback, "", false);
            preview.run();
        });
        received.textProperty().addListener((obs, old, value) -> {
            message(feedback, "", false);
            preview.run();
        });
        search.textProperty().addListener((obs, old, value) -> refresh.run());
        status.valueProperty().addListener((obs, old, value) -> refresh.run());
        getReset("paymentReset", () -> { search.clear(); status.setValue(ALL); table.getSelectionModel().clearSelection(); received.clear(); });
        record.setOnAction(action -> {
            if (record.isDisabled()) return;
            var row = table.getSelectionModel().getSelectedItem();
            if (row == null) return;
            record.setDisable(true);
            try {
                BigDecimal payment = SchemaValidation.money(received.getText());
                ButtonType confirm = new ButtonType("Record Payment", ButtonBar.ButtonData.OK_DONE);
                Dialog<ButtonType> dialog = ManagementDialogs.open(owner(record), "Confirm Client Payment", confirm, ButtonType.CANCEL);
                dialog.getDialogPane().setContent(ManagementDialogs.value("Add " + Money.format(payment)
                        + " to the cumulative paid amount for " + row.event().name() + " ("
                        + clientName(row.event()) + ")?\n\nNew total paid: "
                        + Money.format(row.costs().clientPaid().add(payment)) + "\nRemaining balance: "
                        + Money.format(row.remaining().subtract(payment))));
                ((Button) dialog.getDialogPane().lookupButton(confirm)).setDefaultButton(false);
                ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
                if (dialog.showAndWait().filter(confirm::equals).isEmpty()) return;
                Event updated = data.recordClientPayment(actorId, row.event().key(), row.costs().clientPaid(), payment);
                received.clear();
                refresh.run();
                message(feedback, "Cumulative paid amount saved. Status: " + updated.paymentStatus() + ".", false);
            } catch (IllegalArgumentException failure) {
                refresh.run();
                received.clear();
                message(feedback, failure.getMessage(), true);
            } finally {
                preview.run();
            }
        });
        received.clear();
        refresh.run();
        preview.run();
    }

    void vendorCosts(String route, Integer lastEvent, Consumer<Integer> remember, Consumer<String> navigate) {
        ComboBox<Event> events = get("eventComboBox");
        eventChoices(events, false);
        switch (route) {
            case "djs" -> djColumns();
            case "catering" -> foodColumns();
            default -> speakerColumns();
        }
        Runnable refresh = () -> {
            Event event = events.getValue();
            if (event != null) remember.accept(event.key());
            var costs = event == null ? org.example.event.model.EventCosts.ZERO : data.eventCosts(event.key());
            amount("speakerTotal", costs.speaker());
            amount("djTotal", costs.dj());
            amount("foodTotal", costs.food());
            amount("vendorTotal", costs.speaker().add(costs.dj()).add(costs.food()));
            switch (route) {
                case "djs" -> {
                    this.<TableView<EventDJ>>get("djsTable").getItems().setAll(event == null ? List.of() : data.planning.djs(event));
                    amount("categoryTotal", costs.dj());
                }
                case "catering" -> {
                    this.<TableView<EventFood>>get("cateringTable").getItems().setAll(event == null ? List.of() : data.planning.foods(event));
                    amount("categoryTotal", costs.food());
                }
                default -> {
                    this.<TableView<EventSpeaker>>get("speakersTable").getItems().setAll(event == null ? List.of() : data.planning.speakers(event));
                    amount("categoryTotal", costs.speaker());
                }
            }
        };
        events.valueProperty().addListener((obs, old, value) -> refresh.run());
        events.setValue(events.getItems().stream().filter(event -> event.key().equals(lastEvent)).findFirst()
                .orElseGet(() -> data.events.stream().filter(data.planning::hasBookings).findFirst().orElse(events.getItems().isEmpty() ? null : events.getItems().getFirst())));
        refresh.run();
        vendorTab("navSpeakers", "speakers", route.equals("costs") || route.equals("speakers"), navigate);
        vendorTab("navDJs", "djs", route.equals("djs"), navigate);
        vendorTab("navCatering", "catering", route.equals("catering"), navigate);
    }

    void ticketRevenue() {
        ComboBox<Event> events = get("eventFilter");
        eventChoices(events, true);
        DatePicker from = get("fromDatePicker"), to = get("toDatePicker");
        TableView<TicketRevenueRow> table = get("ticketRevenueTable");
        configureTable(table);
        FinanceTable.column(table, "Event", 150, row -> row.event().name());
        FinanceTable.column(table, "Regular", 66, row -> count(row.tickets(), "Regular"));
        FinanceTable.column(table, "VIP", 55, row -> count(row.tickets(), "VIP"));
        FinanceTable.column(table, "Student", 68, row -> count(row.tickets(), "Student"));
        FinanceTable.column(table, "Total Revenue", 103, row -> revenue(row.tickets()));
        FinanceTable.column(table, "Attended", 76, row -> row.tickets().stream().filter(Ticket::isAttended).count());
        Label feedback = get("revenueFeedback");
        PieChart chart = get("methodChart");
        Runnable refresh = () -> {
            Event event = events.getValue();
            var tickets = validDates(from, to, feedback) ? data.tickets.stream()
                    .filter(ticket -> event == null || event.key().equals(ticket.eventKey()))
                    .filter(ticket -> FinancialData.dateMatches(ticket.soldAt().toLocalDate(), from.getValue(), to.getValue())).toList() : List.<Ticket>of();
            var byEvent = tickets.stream().collect(Collectors.groupingBy(Ticket::eventKey));
            table.getItems().setAll(data.events.stream().filter(row -> byEvent.containsKey(row.key()))
                    .map(row -> new TicketRevenueRow(row, byEvent.get(row.key()))).toList());
            BigDecimal total = revenue(tickets);
            text("ticketsSoldLabel", Integer.toString(tickets.size()));
            amount("revenueLabel", total);
            long attended = tickets.stream().filter(Ticket::isAttended).count();
            text("attendanceRateLabel", tickets.isEmpty() ? "—" : Math.round(attended * 100.0 / tickets.size()) + "%");
            var slices = new java.util.ArrayList<PieChart.Data>();
            for (String method : PAYMENT_METHODS) {
                BigDecimal subtotal = revenue(tickets.stream().filter(ticket -> method.equals(ticket.payment())).toList());
                String percent = total.signum() == 0 ? "0%" : subtotal.multiply(BigDecimal.valueOf(100))
                        .divide(total, 0, java.math.RoundingMode.HALF_UP) + "%";
                text(method.toLowerCase(Locale.ROOT) + "Total", Money.format(subtotal) + " (" + percent + ")");
                if (subtotal.signum() > 0) slices.add(new PieChart.Data(method, subtotal.doubleValue()));
            }
            chart.getData().setAll(slices);
            for (var slice : slices) {
                String style = "accountant-payment-" + slice.getName().toLowerCase(Locale.ROOT);
                slice.getNode().getStyleClass().add(style);
            }
        };
        events.valueProperty().addListener((obs, old, value) -> refresh.run());
        watchDates(from, to, refresh);
        getReset("revenueReset", () -> { events.setValue(null); from.setValue(null); to.setValue(null); });
        refresh.run();
    }

    void profit() {
        var rows = FinancialData.summaries(data);
        TableView<EventFinancialSummary> table = get("profitTable");
        configureTable(table);
        for (int i = 0; i < PROFIT_HEADERS.size(); i++) {
            int column = i;
            FinanceTable.column(table, PROFIT_HEADERS.get(i), i == 0 ? 140 : 96, row -> profitRow(row).get(column));
        }
        table.getItems().setAll(rows);
        financialDetails(table);
        var totals = FinancialData.totals(rows);
        amount("breakdownPaid", FinancialData.sum(rows, row -> row.costs().clientPaid()));
        amount("breakdownTickets", FinancialData.sum(rows, EventFinancialSummary::ticketRevenue));
        amount("breakdownCosts", totals.expenses());
        amount("breakdownProfit", totals.profit());
        var positive = rows.stream().filter(row -> row.profit().signum() > 0)
                .sorted(Comparator.comparing(EventFinancialSummary::profit).reversed()).limit(5).toList();
        var negative = rows.stream().filter(row -> row.profit().signum() < 0)
                .sorted(Comparator.comparing(EventFinancialSummary::profit)).toList();
        ranking(get("topEventsTable"), positive);
        ranking(get("lossEventsTable"), negative);
        Label feedback = get("profitFeedback");
        Button export = get("exportCsvButton"), print = get("printButton");
        export.setDisable(rows.isEmpty());
        print.setDisable(rows.isEmpty());
        export.setOnAction(e -> ReportActions.export(owner(export), "Profit Summary", "profit-summary-" + LocalDate.now() + ".csv", PROFIT_HEADERS,
                table.getItems().stream().map(AccountantViews::profitRow).toList(), (message, error) -> message(feedback, message, error)));
        print.setOnAction(e -> ReportActions.print(owner(print), "Profit Summary", LocalDate.now().toString(), PROFIT_HEADERS,
                table.getItems().stream().map(AccountantViews::profitRow).toList(), (message, error) -> message(feedback, message, error)));
    }

    private void paymentColumns(TableView<EventFinancialSummary> table) {
        configureTable(table);
        FinanceTable.empty(table, "No matching event balances.");
        FinanceTable.column(table, "Event", 140, row -> row.event().name());
        FinanceTable.column(table, "Client", 113, row -> clientName(row.event()));
        FinanceTable.column(table, "Budget", 78, EventFinancialSummary::budget);
        FinanceTable.column(table, "Paid", 70, row -> row.costs().clientPaid());
        FinanceTable.column(table, "Remaining", 85, EventFinancialSummary::remaining);
        FinanceTable.column(table, "Payment Status", 110, EventFinancialSummary::paymentStatus);
    }

    private void speakerColumns() {
        TableView<EventSpeaker> table = get("speakersTable");
        configureTable(table);
        FinanceTable.empty(table, "No speaker bookings for this event.");
        FinanceTable.column(table, "Speaker", 150, row -> data.planning.speaker(row.speakerId()).name());
        FinanceTable.column(table, "Session Time", 105, EventSpeaker::sessionTime);
        FinanceTable.column(table, "Topic", 235, EventSpeaker::topic);
        FinanceTable.column(table, "Agreed Fee", 105, EventSpeaker::agreedFee);
    }

    private void djColumns() {
        TableView<EventDJ> table = get("djsTable");
        configureTable(table);
        FinanceTable.empty(table, "No DJ bookings for this event.");
        FinanceTable.column(table, "DJ", 150, row -> data.planning.dj(row.djId()).fullName());
        FinanceTable.column(table, "Start", 105, EventDJ::performanceStart);
        FinanceTable.column(table, "End", 105, EventDJ::performanceEnd);
        FinanceTable.column(table, "Agreed Cost", 120, EventDJ::agreedCost);
    }

    private void foodColumns() {
        TableView<EventFood> table = get("cateringTable");
        configureTable(table);
        FinanceTable.empty(table, "No catering bookings for this event.");
        FinanceTable.column(table, "Menu", 150, row -> data.planning.food(row.foodId()).menuName());
        FinanceTable.column(table, "Serving Time", 105, EventFood::servingTime);
        FinanceTable.column(table, "Servings", 85, EventFood::servingsCount);
        FinanceTable.column(table, "Unit Cost", 105, EventFood::agreedUnitCost);
        FinanceTable.column(table, "Line Total", 105, EventFood::totalCost);
    }

    private void ranking(TableView<EventFinancialSummary> table, List<EventFinancialSummary> rows) {
        configureTable(table);
        FinanceTable.column(table, "#", 40, row -> rows.indexOf(row) + 1);
        FinanceTable.column(table, "Event", 171, row -> row.event().name());
        FinanceTable.column(table, "Net Profit", 95, EventFinancialSummary::profit);
        table.getItems().setAll(rows);
        financialDetails(table);
    }

    private void financialDetails(TableView<EventFinancialSummary> table) {
        table.setRowFactory(view -> {
            TableRow<EventFinancialSummary> row = new TableRow<>();
            row.setOnMouseClicked(action -> {
                if (action.getClickCount() != 2 || row.isEmpty()) return;
                var summary = row.getItem();
                var close = ButtonType.CLOSE;
                Dialog<ButtonType> dialog =
                        ManagementDialogs.open(owner(table), "Financial Details", close);
                GridPane detail = ManagementDialogs.fields();
                List<String> labels = List.of("Event", "Budget", "Client Paid", "Remaining", "Payment Status",
                        "Ticket Revenue", "Venue Cost", "Speakers", "DJs", "Catering", "Total Expenses", "Net Profit");
                List<Object> values = List.of(summary.event().name(), summary.budget(), summary.costs().clientPaid(),
                        summary.remaining(), summary.paymentStatus(), summary.ticketRevenue(), summary.costs().venue(),
                        summary.costs().speaker(), summary.costs().dj(), summary.costs().food(), summary.costs().expenses(), summary.profit());
                for (int i = 0; i < labels.size(); i++) {
                    detail.addRow(i, new Label(labels.get(i)), ManagementDialogs.value(values.get(i) instanceof BigDecimal money
                            ? Money.format(money) : values.get(i).toString()));
                }
                dialog.getDialogPane().setContent(detail);
                dialog.showAndWait();
            });
            return row;
        });
    }

    private void eventChoices(ComboBox<Event> events, boolean allOption) {
        events.getItems().setAll(data.events.stream().sorted(Comparator.comparing(Event::date).thenComparing(Event::name)).toList());
        if (allOption) events.getItems().addFirst(null);
        events.setConverter(new StringConverter<>() {
            @Override public String toString(Event event) {
                return event == null ? allOption ? "All Events" : "" : event.name() + " (" + event.id() + ")";
            }
            @Override public Event fromString(String text) { return null; }
        });
    }

    private void vendorTab(String id, String route, boolean active, Consumer<String> navigate) {
        Button button = get(id);
        button.setStyle("");
        button.getStyleClass().addAll("dashboard-action", "organizer-tab");
        if (!active) button.getStyleClass().add("finance-secondary");
        else button.setAccessibleHelp("Current category");
        button.setOnAction(action -> { if (!active) navigate.accept(route); });
    }

    private static List<Object> budgetRow(EventFinancialSummary row) {
        return List.of(row.event().name(), row.event().date(), row.budget(), row.costs().venue(),
                row.costs().expenses().subtract(row.costs().venue()), row.costs().expenses(),
                row.budget().subtract(row.costs().expenses()));
    }

    private static List<Object> profitRow(EventFinancialSummary row) {
        return List.of(row.event().name(), row.costs().clientPaid(), row.ticketRevenue(), row.costs().expenses(), row.profit());
    }

    private static long count(List<Ticket> tickets, String type) {
        return tickets.stream().filter(ticket -> ticket.type().equals(type)).count();
    }

    private static BigDecimal revenue(List<Ticket> tickets) {
        return tickets.stream().map(Ticket::price).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private String clientName(Event event) { return EventDialogs.clientName(data.clients, event.clientKey()); }
    private static boolean matches(String value, String query) { return value.toLowerCase(Locale.ROOT).contains(query.strip().toLowerCase(Locale.ROOT)); }
    private void text(String id, String value) { this.<Label>get(id).setText(value); }
    private void field(String id, String value) { this.<TextField>get(id).setText(value); }
    private void amount(String id, BigDecimal value) { text(id, Money.format(value)); }
    private static Window owner(Node node) { return node.getScene().getWindow(); }
    private void getReset(String id, Runnable action) { this.<Button>get(id).setOnAction(e -> action.run()); }

    private static void configureTable(TableView<?> table) {
        if (!table.getStyleClass().contains("events-table")) table.getStyleClass().addAll("events-table", "management-table");
        table.getColumns().clear();
        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        FinanceTable.fit(table);
        FinanceTable.empty(table, "No matching records.");
    }

    private static void message(Label label, String text, boolean error) {
        label.getStyleClass().setAll("label", error ? "client-form-error" : "finance-feedback");
        label.setText(text);
        label.setVisible(!text.isBlank());
        label.setManaged(!text.isBlank());
    }

    private static boolean validDates(DatePicker from, DatePicker to, Label feedback) {
        boolean valid = from.getValue() == null || to.getValue() == null || !from.getValue().isAfter(to.getValue());
        message(feedback, valid ? "" : "From Date must be on or before To Date.", !valid);
        return valid;
    }

    private static void watchDates(DatePicker from, DatePicker to, Runnable refresh) {
        from.setEditable(false);
        to.setEditable(false);
        from.valueProperty().addListener((obs, old, value) -> refresh.run());
        to.valueProperty().addListener((obs, old, value) -> refresh.run());
    }

    private record TicketRevenueRow(Event event, List<Ticket> tickets) {}
}

