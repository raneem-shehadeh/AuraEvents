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
import org.example.event.controller.shared.FinanceTable;
import org.example.event.controller.shared.ReportActions;
import org.example.event.controller.shared.DashboardEventsModal;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.controller.shared.StatusBadgeCell;
import org.example.event.model.Event;
import org.example.event.dao.FinanceDAO;
import org.example.event.model.FinanceSnapshot.*;
import org.example.event.util.Navigation;
import javafx.scene.Scene;
import java.util.concurrent.Callable;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import org.example.event.dao.DashboardDAO;
import org.example.event.dao.EventDAO;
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

    AccountantViews(FXMLLoader loader) {
        this.loader = loader;
    }

    private final FinanceDAO dao = new FinanceDAO();
    private Navigation navigation;
    private Scene scene;
    private BooleanSupplier active;
    private int request;

    void connect(Navigation navigation, Scene scene, BooleanSupplier active) {
        this.navigation = navigation;
        this.scene = scene;
        this.active = active;
    }

    private <T> void load(Callable<T> query, Consumer<T> success, Consumer<String> failure) {
        int token = ++request;
        navigation.manage(scene, query, result -> {
            if (token == request && active.getAsBoolean()) success.accept(result);
        }, error -> {
            if (token == request && active.getAsBoolean()) failure.accept(error);
        });
    }

    private static final class Rows {
        private List<Row> values = List.of();
    }

    @SuppressWarnings("unchecked")
    <T> T get(String id) {
        return (T) Objects.requireNonNull(loader.getNamespace().get(id), id);
    }

    void dashboard() {
        var actor = navigation.currentUser();
        text("greeting", "Welcome back, " + actor.fullName());
        text("today", EventDAO.today().format(DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH)));
        TableView<Row> table = get("paymentsDueTable");
        if (table.getColumns().isEmpty()) paymentColumns(table);
        dashboardUnavailable("Loading dashboard…");
        var dashboards = new DashboardDAO();
        load(() -> dashboards.loadAccountantDashboard(actor), this::renderDashboard, this::dashboardUnavailable);
    }

    private void dashboardUnavailable(String feedback) {
        for (String id : List.of("totalRevenue", "totalExpenses", "totalProfit", "totalOutstanding",
                "lossEvent", "lossProfit", "unpaidEvent", "unpaidDate")) text(id, "—");
        this.<Label>get("unpaidStatus").setVisible(false);
        this.<Button>get("viewAll").setDisable(true);
        TableView<Row> table = get("paymentsDueTable");
        table.getItems().clear();
        FinanceTable.empty(table, feedback);
        this.<BarChart<String, Number>>get("revenueExpensesChart").getData().clear();
    }

    private void renderDashboard(DashboardDAO.Accountant dashboard) {
        var rows = dashboard.finance();
        var totals = FinancialData.persistedTotals(rows);
        var today = dashboard.today();
        text("today", today.format(DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH)));
        amount("totalRevenue", totals.revenue());
        amount("totalExpenses", totals.expenses());
        amount("totalProfit", totals.profit());
        amount("totalOutstanding", totals.amountDue());
        this.<Label>get("totalOutstanding").setTooltip(new javafx.scene.control.Tooltip(
                "Positive event balances only. Net remaining after overpayments: " + Money.format(totals.netRemaining())));

        var due = rows.stream().filter(row -> row.remaining().signum() > 0)
                .sorted(Comparator.comparing(Row::date)).toList();
        TableView<Row> table = get("paymentsDueTable");
        if (table.getColumns().isEmpty()) paymentColumns(table);
        FinanceTable.empty(table, "No balances are due.");
        table.getItems().setAll(due.stream().limit(4).toList());
        financialDetails(table);
        Button viewAll = get("viewAll");
        viewAll.setDisable(due.isEmpty());
        viewAll.setOnAction(action -> {
            TableView<Row> all = new TableView<>();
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
        for (var month : FinancialData.persistedMonths(rows)) {
            String label = month.month().getMonth().getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
                    + " " + month.month().getYear();
            revenue.getData().add(new XYChart.Data<>(label, month.totals().revenue()));
            expenses.getData().add(new XYChart.Data<>(label, month.totals().expenses()));
        }
        chart.getData().setAll(List.of(revenue, expenses));

        var loss = rows.stream().filter(row -> row.profit().signum() < 0)
                .min(Comparator.comparing(Row::profit)).orElse(null);
        text("lossEvent", loss == null ? "No loss-making events" : loss.title());
        text("lossProfit", loss == null ? "—" : Money.format(loss.profit()));
        var upcoming = due.stream().filter(row -> !row.date().isBefore(today)
                        && !row.date().isAfter(today.plusDays(7)) && !"Cancelled".equals(row.status()))
                .findFirst().orElse(null);
        text("unpaidEvent", upcoming == null ? "No payments due" : upcoming.title());
        text("unpaidDate", upcoming == null ? "" : EventDialogs.DATE.format(upcoming.date()));
        Label dueStatus = get("unpaidStatus");
        dueStatus.setVisible(upcoming != null);
        StatusBadgeCell.styleBadge(dueStatus, upcoming == null ? "" : upcoming.paymentStatus());
    }

    void budgets() {
        TableView<Row> table = get("eventBudgetsTable");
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
        var snapshot = new Rows();
        Runnable refresh = () -> {
            boolean valid = validDates(from, to, feedback);
            table.getItems().setAll(valid ? snapshot.values.stream()
                    .filter(row -> matches(row.title(), search.getText()) || matches(row.displayId(), search.getText()))
                    .filter(row -> ALL.equals(status.getValue()) || row.status().equals(status.getValue()))
                    .filter(row -> FinancialData.dateMatches(row.date(), from.getValue(), to.getValue()))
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
        var actor = navigation.currentUser();
        FinanceTable.empty(table, "Loading budgets…");
        load(() -> dao.loadEventBudgets(actor), rows -> {
            snapshot.values = rows;
            FinanceTable.empty(table, "No matching records.");
            refresh.run();
        }, error -> FinanceTable.empty(table, error));
    }

    void payments() {
        var actor = navigation.currentUser();
        int actorId = actor.employeeKey();
        TableView<Row> table = get("paymentsTable");
        paymentColumns(table);
        TextField search = get("clientSearchField"), received = get("amountField");
        ComboBox<String> status = get("statusFilter");
        status.getItems().setAll(ALL, "Unpaid", "Partial", "Paid");
        status.setValue(ALL);
        SchemaValidation.restrictMoney(received);
        Label feedback = get("paymentFeedback");
        Button record = get("recordPaymentButton");
        var snapshot = new Rows();
        class Payments {
            private boolean ready;
            private boolean refreshingSelection;
            private String result = "";
            private boolean resultError;

            void filter() {
                Row selected = table.getSelectionModel().getSelectedItem();
                var filtered = snapshot.values.stream()
                        .filter(row -> matches(row.client(), search.getText()) || matches(row.title(), search.getText()))
                        .filter(row -> ALL.equals(status.getValue()) || row.paymentStatus().equals(status.getValue())).toList();
                refreshingSelection = true;
                table.getItems().setAll(filtered);
                if (selected != null) filtered.stream().filter(row -> row.id() == selected.id())
                        .findFirst().ifPresent(table.getSelectionModel()::select);
                refreshingSelection = false;
                preview();
            }

            void preview() {
                Row row = table.getSelectionModel().getSelectedItem();
                var pending = navigation.pendingPayment(actorId);
                BigDecimal additional = BigDecimal.ZERO;
                boolean valid = false;
                String text = result;
                boolean error = resultError;
                if (pending == null && row != null && !received.getText().isBlank()) {
                    try {
                        additional = SchemaValidation.money(received.getText());
                        FinanceDAO.validatePayment(row.preview(), additional);
                        valid = true;
                    } catch (IllegalArgumentException failure) {
                        additional = BigDecimal.ZERO;
                        if (text.isEmpty()) {
                            text = failure.getMessage();
                            error = true;
                        }
                    }
                }
                if (pending == null && row != null && text.isEmpty()
                        && !List.of("Confirmed", "Completed").contains(row.status())) {
                    text = "Payments are allowed only for Confirmed or Completed events.";
                    error = true;
                }
                field("eventField", row == null ? "" : row.title());
                field("clientField", row == null ? "" : row.client());
                field("budgetField", row == null ? "" : Money.format(row.budget()));
                field("paidField", row == null ? "" : Money.format(row.costs().clientPaid()));
                String nextStatus = row == null ? "" : row.paymentStatus();
                if (valid) nextStatus = additional.compareTo(row.remaining()) == 0 ? "Paid" : "Partial";
                field("paymentStatusField", nextStatus);
                text("remainingLabel", row == null ? "—" : Money.format(row.remaining().subtract(additional)));
                if (pending != null) {
                    var attempted = pending.preview();
                    text = pending.uncertain()
                            ? "Payment outcome unknown for " + attempted.title() + " (" + attempted.client()
                              + "), amount " + Money.format(pending.amount()) + ", previously paid "
                              + Money.format(attempted.paid()) + ". "
                              + (ready ? "Verify the payment independently before clearing this attempt."
                                       : "Use Reset to reload the current balance. " + result)
                            : "Recording payment…";
                    error = pending.uncertain();
                }
                message(feedback, text, error);
                received.setDisable(!ready || pending != null);
                record.setText(pending != null && pending.uncertain() ? "Reconcile Payment" : "Record Payment");
                record.setDisable(!ready || (pending == null ? !valid : !pending.uncertain()));
            }

            void reload(Integer eventId, String entered, String notice, boolean error) {
                ready = false;
                result = "Loading balances…";
                resultError = false;
                refreshingSelection = true;
                received.setText(entered);
                refreshingSelection = false;
                preview();
                load(() -> dao.loadClientPayments(actor), rows -> {
                    snapshot.values = rows;
                    ready = true;
                    result = notice;
                    resultError = error;
                    filter();
                    refreshingSelection = true;
                    if (eventId != null) table.getItems().stream().filter(row -> row.id() == eventId)
                            .findFirst().ifPresent(table.getSelectionModel()::select);
                    received.setText(entered);
                    refreshingSelection = false;
                    preview();
                }, failure -> {
                    snapshot.values = List.of();
                    result = notice.isBlank() ? failure : notice + " Could not refresh the balance. Use Reset to reload.";
                    resultError = true;
                    filter();
                });
            }

            void submit() {
                var pending = navigation.pendingPayment(actorId);
                if (pending != null) {
                    if (!pending.uncertain() || !ready) return;
                    var current = snapshot.values.stream().filter(row -> row.id() == pending.preview().eventId()).findFirst();
                    if (confirm(record, "Reconcile Client Payment",
                            "Current paid amount: " + current.map(row -> Money.format(row.costs().clientPaid())).orElse("event unavailable")
                            + "\nThis balance cannot establish the outcome of this payment. Clear the attempt only after independent verification.",
                            "Clear Attempt")) {
                        navigation.clearPayment(actorId, pending);
                        received.clear();
                        preview();
                    }
                    return;
                }
                Row row = table.getSelectionModel().getSelectedItem();
                if (!ready || row == null || record.isDisabled()) return;
                String entered = received.getText();
                BigDecimal payment = SchemaValidation.money(entered);
                Preview original = row.preview();
                BigDecimal paid = FinanceDAO.validatePayment(original, payment);
                if (!confirm(record, "Confirm Client Payment", "Add " + Money.format(payment)
                        + " to the cumulative paid amount for " + row.title() + " (" + row.client() + ")?\n\nNew total paid: "
                        + Money.format(paid) + "\nRemaining balance: " + Money.format(row.budget().subtract(paid)), "Record Payment")) return;

                var attempt = new Navigation.PendingPayment(original, payment, false);
                if (!navigation.startPayment(actorId, attempt)) return;
                preview();
                load(() -> {
                    try {
                        return dao.recordClientPayment(actor, original, payment);
                    } catch (FinanceDAO.UncertainPayment uncertain) {
                        navigation.markPaymentUncertain(actorId, attempt);
                        return null;
                    } finally {
                        navigation.clearPayment(actorId, attempt);
                    }
                }, saved -> {
                    if (saved == null) reload(row.id(), entered, "", true);
                    else reload(row.id(), "", "Cumulative paid amount saved. Status: " + saved.status() + ".", false);
                }, error -> reload(row.id(), entered, error, true));
            }
        }
        var payments = new Payments();
        table.getSelectionModel().selectedItemProperty().addListener((obs, old, row) -> {
            if (payments.refreshingSelection) return;
            received.clear();
            payments.result = "";
            payments.preview();
        });
        received.textProperty().addListener((obs, old, value) -> {
            if (payments.refreshingSelection) return;
            payments.result = "";
            payments.preview();
        });
        search.textProperty().addListener((obs, old, value) -> payments.filter());
        status.valueProperty().addListener((obs, old, value) -> payments.filter());
        getReset("paymentReset", () -> {
            var pending = navigation.pendingPayment(actorId);
            if (pending != null && !pending.uncertain()) return;
            search.clear();
            status.setValue(ALL);
            table.getSelectionModel().clearSelection();
            received.clear();
            payments.reload(null, "", "", false);
        });
        record.setOnAction(action -> payments.submit());
        payments.reload(null, "", "", false);
    }

    private static boolean confirm(Button owner, String title, String message, String action) {
        var yes = new ButtonType(action, ButtonBar.ButtonData.OK_DONE);
        Dialog<ButtonType> dialog = ManagementDialogs.open(owner(owner), title, yes, ButtonType.CANCEL);
        dialog.getDialogPane().setContent(ManagementDialogs.value(message));
        ((Button) dialog.getDialogPane().lookupButton(yes)).setDefaultButton(false);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        return dialog.showAndWait().filter(yes::equals).isPresent();
    }

    void vendorCosts(String route, Integer lastEvent, Consumer<Integer> remember, Consumer<String> navigate) {
        ComboBox<Choice> events = get("eventComboBox");
        var speakers = route.equals("costs") || route.equals("speakers") ? speakerColumns() : null;
        var djs = route.equals("djs") ? djColumns() : null;
        var food = route.equals("catering") ? foodColumns() : null;
        var table = speakers != null ? speakers : djs != null ? djs : food;
        var actor = navigation.currentUser();
        class VendorLoad {
            private boolean settingChoice;

            void refresh(Integer eventId) {
                table.getItems().clear();
                FinanceTable.empty(table, "Loading vendor costs…");
                for (String label : List.of("speakerTotal", "djTotal", "foodTotal", "vendorTotal", "categoryTotal")) {
                    text(label, "—");
                }
                load(() -> dao.loadVendorCosts(actor, eventId), snapshot -> {
                    settingChoice = true;
                    events.getItems().setAll(snapshot.choices());
                    events.setValue(snapshot.selected());
                    settingChoice = false;
                    if (snapshot.selected() != null) remember.accept(snapshot.selected().id());
                    var speakerTotal = sum(snapshot.speakers(), SpeakerCost::fee);
                    var djTotal = sum(snapshot.djs(), DjCost::cost);
                    var foodTotal = sum(snapshot.food(), FoodCost::total);
                    amount("speakerTotal", speakerTotal);
                    amount("djTotal", djTotal);
                    amount("foodTotal", foodTotal);
                    amount("vendorTotal", speakerTotal.add(djTotal).add(foodTotal));
                    if (speakers != null) {
                        speakers.getItems().setAll(snapshot.speakers());
                        amount("categoryTotal", speakerTotal);
                        FinanceTable.empty(table, "No speaker bookings for this event.");
                    } else if (djs != null) {
                        djs.getItems().setAll(snapshot.djs());
                        amount("categoryTotal", djTotal);
                        FinanceTable.empty(table, "No DJ bookings for this event.");
                    } else {
                        food.getItems().setAll(snapshot.food());
                        amount("categoryTotal", foodTotal);
                        FinanceTable.empty(table, "No catering bookings for this event.");
                    }
                }, error -> FinanceTable.empty(table, error));
            }
        }
        var vendor = new VendorLoad();
        events.valueProperty().addListener((obs, old, value) -> {
            if (!vendor.settingChoice && value != null) vendor.refresh(value.id());
        });
        vendorTab("navSpeakers", "speakers", speakers != null, navigate);
        vendorTab("navDJs", "djs", djs != null, navigate);
        vendorTab("navCatering", "catering", food != null, navigate);
        vendor.refresh(lastEvent);
    }

    void ticketRevenue() {
        ComboBox<Choice> events = get("eventFilter");
        var all = new Choice(0, "All Events", false);
        events.getItems().setAll(all);
        events.setValue(all);
        DatePicker from = get("fromDatePicker"), to = get("toDatePicker");
        TableView<TicketRevenueRow> table = get("ticketRevenueTable");
        configureTable(table);
        FinanceTable.column(table, "Event", 150, row -> row.groups().getFirst().event());
        FinanceTable.column(table, "Regular", 66, row -> count(row.groups(), "Regular"));
        FinanceTable.column(table, "VIP", 55, row -> count(row.groups(), "VIP"));
        FinanceTable.column(table, "Student", 68, row -> count(row.groups(), "Student"));
        FinanceTable.column(table, "Total Revenue", 103, row -> sum(row.groups(), SalesGroup::revenue));
        FinanceTable.column(table, "Attended", 76, row -> row.groups().stream().mapToLong(SalesGroup::attended).sum());
        Label feedback = get("revenueFeedback");
        PieChart chart = get("methodChart");
        Consumer<List<SalesGroup>> render = groups -> {
            var grouped = groups.stream().collect(Collectors.groupingBy(SalesGroup::eventId,
                    java.util.LinkedHashMap::new, Collectors.toList()));
            table.getItems().setAll(grouped.values().stream().map(TicketRevenueRow::new).toList());
            long sold = groups.stream().mapToLong(SalesGroup::sold).sum();
            long attended = groups.stream().mapToLong(SalesGroup::attended).sum();
            var total = sum(groups, SalesGroup::revenue);
            text("ticketsSoldLabel", Long.toString(sold));
            amount("revenueLabel", total);
            text("attendanceRateLabel", sold == 0 ? "—" : Math.round(attended * 100.0 / sold) + "%");
            var slices = new java.util.ArrayList<PieChart.Data>();
            for (String method : PAYMENT_METHODS) {
                var subtotal = sum(groups.stream().filter(group -> method.equals(group.method())).toList(), SalesGroup::revenue);
                String percent = total.signum() == 0 ? "0%" : subtotal.multiply(BigDecimal.valueOf(100))
                        .divide(total, 0, java.math.RoundingMode.HALF_UP) + "%";
                text(method.toLowerCase(Locale.ROOT) + "Total", Money.format(subtotal) + " (" + percent + ")");
                if (subtotal.signum() > 0) slices.add(new PieChart.Data(method, subtotal.doubleValue()));
            }
            chart.getData().setAll(slices);
            for (var slice : slices) {
                slice.getNode().getStyleClass().add("accountant-payment-" + slice.getName().toLowerCase(Locale.ROOT));
            }
        };
        var actor = navigation.currentUser();
        class SalesLoad {
            private boolean settingChoice;

            void refresh() {
                render.accept(List.of());
                if (!validDates(from, to, feedback)) {
                    request++;
                    FinanceTable.empty(table, "No matching records.");
                    return;
                }
                Choice selected = events.getValue();
                Integer eventId = selected == null || selected.id() == 0 ? null : selected.id();
                LocalDate first = from.getValue(), last = to.getValue();
                FinanceTable.empty(table, "Loading ticket revenue…");
                load(() -> dao.loadTicketRevenue(actor, eventId, first, last), snapshot -> {
                    settingChoice = true;
                    events.getItems().setAll(all);
                    events.getItems().addAll(snapshot.choices());
                    var current = snapshot.choices().stream().filter(choice -> Integer.valueOf(choice.id()).equals(eventId))
                            .findFirst().orElse(all);
                    events.setValue(current);
                    settingChoice = false;
                    if (eventId != null && current == all) {
                        refresh();
                        return;
                    }
                    FinanceTable.empty(table, "No matching records.");
                    render.accept(snapshot.groups());
                }, error -> {
                    FinanceTable.empty(table, error);
                    message(feedback, error, true);
                });
            }
        }
        var sales = new SalesLoad();
        events.valueProperty().addListener((obs, old, value) -> { if (!sales.settingChoice) sales.refresh(); });
        watchDates(from, to, sales::refresh);
        getReset("revenueReset", () -> { events.setValue(all); from.setValue(null); to.setValue(null); });
        sales.refresh();
    }

    void profit() {
        TableView<Row> table = get("profitTable");
        configureTable(table);
        for (int i = 0; i < PROFIT_HEADERS.size(); i++) {
            int column = i;
            FinanceTable.column(table, PROFIT_HEADERS.get(i), i == 0 ? 140 : 96, row -> profitRow(row).get(column));
        }

        financialDetails(table);
        Label feedback = get("profitFeedback");
        Button export = get("exportCsvButton"), print = get("printButton");
        export.setDisable(true);
        print.setDisable(true);
        export.setOnAction(e -> ReportActions.export(owner(export), "Profit Summary", "profit-summary-" + LocalDate.now() + ".csv", PROFIT_HEADERS,
                table.getItems().stream().map(AccountantViews::profitRow).toList(), (message, error) -> message(feedback, message, error)));
        print.setOnAction(e -> ReportActions.print(owner(print), "Profit Summary", LocalDate.now().toString(), PROFIT_HEADERS,
                table.getItems().stream().map(AccountantViews::profitRow).toList(), (message, error) -> message(feedback, message, error)));
        var actor = navigation.currentUser();
        FinanceTable.empty(table, "Loading profits…");
        load(() -> dao.loadProfitSummary(actor), rows -> {
            table.getItems().setAll(rows);
            FinanceTable.empty(table, "No matching records.");
            amount("breakdownPaid", sum(rows, row -> row.costs().clientPaid()));
            amount("breakdownTickets", sum(rows, Row::ticketRevenue));
            amount("breakdownCosts", sum(rows, Row::expenses));
            amount("breakdownProfit", sum(rows, Row::profit));
            var positive = rows.stream().filter(row -> row.profit().signum() > 0)
                    .sorted(Comparator.comparing(Row::profit).reversed()).limit(5).toList();
            var negative = rows.stream().filter(row -> row.profit().signum() < 0)
                    .sorted(Comparator.comparing(Row::profit)).toList();
            ranking(get("topEventsTable"), positive);
            ranking(get("lossEventsTable"), negative);
            export.setDisable(rows.isEmpty());
            print.setDisable(rows.isEmpty());
        }, error -> {
            FinanceTable.empty(table, error);
            message(feedback, error, true);
        });
    }

    private void paymentColumns(TableView<Row> table) {
        configureTable(table);
        FinanceTable.empty(table, "No matching event balances.");
        FinanceTable.column(table, "Event", 140, row -> row.title());
        FinanceTable.column(table, "Client", 113, row -> row.client());
        FinanceTable.column(table, "Budget", 78, Row::budget);
        FinanceTable.column(table, "Paid", 70, row -> row.costs().clientPaid());
        FinanceTable.column(table, "Remaining", 85, Row::remaining);
        FinanceTable.column(table, "Payment Status", 110, Row::paymentStatus);
    }

    private TableView<SpeakerCost> speakerColumns() {
        TableView<SpeakerCost> table = get("speakersTable");
        configureTable(table);
        FinanceTable.column(table, "Speaker", 150, SpeakerCost::name);
        FinanceTable.column(table, "Session Time", 105, SpeakerCost::time);
        FinanceTable.column(table, "Topic", 235, SpeakerCost::topic);
        FinanceTable.column(table, "Agreed Fee", 105, SpeakerCost::fee);
        return table;
    }

    private TableView<DjCost> djColumns() {
        TableView<DjCost> table = get("djsTable");
        configureTable(table);
        FinanceTable.column(table, "DJ", 150, DjCost::name);
        FinanceTable.column(table, "Start", 105, DjCost::start);
        FinanceTable.column(table, "End", 105, DjCost::end);
        FinanceTable.column(table, "Agreed Cost", 120, DjCost::cost);
        return table;
    }

    private TableView<FoodCost> foodColumns() {
        TableView<FoodCost> table = get("cateringTable");
        configureTable(table);
        FinanceTable.column(table, "Menu", 150, FoodCost::menu);
        FinanceTable.column(table, "Serving Time", 105, FoodCost::time);
        FinanceTable.column(table, "Servings", 85, FoodCost::servings);
        FinanceTable.column(table, "Unit Cost", 105, FoodCost::unitCost);
        FinanceTable.column(table, "Line Total", 105, FoodCost::total);
        return table;
    }

    private void ranking(TableView<Row> table, List<Row> rows) {
        configureTable(table);
        FinanceTable.column(table, "#", 40, row -> rows.indexOf(row) + 1);
        FinanceTable.column(table, "Event", 171, row -> row.title());
        FinanceTable.column(table, "Net Profit", 95, Row::profit);
        table.getItems().setAll(rows);
        financialDetails(table);
    }

    private void financialDetails(TableView<Row> table) {
        table.setRowFactory(view -> {
            TableRow<Row> row = new TableRow<>();
            row.setOnMouseClicked(action -> {
                if (action.getClickCount() != 2 || row.isEmpty()) return;
                var summary = row.getItem();
                var close = ButtonType.CLOSE;
                Dialog<ButtonType> dialog =
                        ManagementDialogs.open(owner(table), "Financial Details", close);
                GridPane detail = ManagementDialogs.fields();
                List<String> labels = List.of("Event", "Budget", "Client Paid", "Remaining", "Payment Status",
                        "Ticket Revenue", "Venue Cost", "Speakers", "DJs", "Catering", "Total Expenses", "Net Profit");
                List<Object> values = List.of(summary.title(), summary.budget(), summary.costs().clientPaid(),
                        summary.remaining(), summary.paymentStatus(), summary.ticketRevenue(), summary.costs().venue(),
                        summary.costs().speaker(), summary.costs().dj(), summary.costs().food(), summary.expenses(), summary.profit());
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

    private void vendorTab(String id, String route, boolean active, Consumer<String> navigate) {
        Button button = get(id);
        button.setStyle("");
        button.getStyleClass().addAll("dashboard-action", "organizer-tab");
        if (!active) button.getStyleClass().add("finance-secondary");
        else button.setAccessibleHelp("Current category");
        button.setOnAction(action -> { if (!active) navigate.accept(route); });
    }

    private static List<Object> budgetRow(Row row) {
        return List.of(row.title(), row.date(), row.budget(), row.costs().venue(),
                row.expenses().subtract(row.costs().venue()), row.expenses(), row.budget().subtract(row.expenses()));
    }

    private static List<Object> profitRow(Row row) {
        return List.of(row.title(), row.costs().clientPaid(), row.ticketRevenue(), row.expenses(), row.profit());
    }

    private static long count(List<SalesGroup> groups, String type) {
        return groups.stream().filter(group -> group.type().equals(type)).mapToLong(SalesGroup::sold).sum();
    }

    private static <T> BigDecimal sum(List<T> rows, Function<T, BigDecimal> amount) {
        return rows.stream().map(amount).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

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

    private record TicketRevenueRow(List<SalesGroup> groups) {}
}

