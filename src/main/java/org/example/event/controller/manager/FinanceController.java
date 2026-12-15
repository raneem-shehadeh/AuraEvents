package org.example.event.controller.manager;

import javafx.fxml.FXML;
import org.example.event.controller.shared.FinanceTable;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.PieChart;
import javafx.scene.chart.XYChart;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import org.example.event.controller.shared.StatusBadgeCell;
import org.example.event.model.FinanceSnapshot.Row;
import org.example.event.dao.FinanceDAO;
import org.example.event.util.Navigation;
import javafx.scene.Scene;
import java.util.function.BooleanSupplier;
import org.example.event.util.FinancialData;
import org.example.event.util.Money;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class FinanceController {
    private static final String ALL = "All";
    private static final List<String> STATUSES = List.of("Paid", "Partial", "Unpaid");

    @FXML private DatePicker fromDate;
    @FXML private DatePicker toDate;
    @FXML private ComboBox<String> paymentStatus;
    @FXML private Label filterError;
    @FXML private Label totalRevenue;
    @FXML private Label totalExpenses;
    @FXML private Label netProfit;
    @FXML private Label outstanding;
    @FXML private BarChart<String, Number> monthlyChart;
    @FXML private PieChart paymentChart;
    @FXML private Label noPaymentData;
    @FXML private HBox paymentLegend;
    @FXML private TableView<Row> financeTable;
    @FXML private TableView<Ranked> topTable;

    private final FinanceDAO dao = new FinanceDAO();
    private Navigation navigation;
    private Scene scene;
    private BooleanSupplier active;
    private List<Row> snapshot = List.of();
    private String loadError = "";
    private int request;

    private record Ranked(int rank, Row row) {}

    @FXML
    private void initialize() {
        paymentStatus.getItems().setAll(ALL);
        paymentStatus.getItems().addAll(STATUSES);
        paymentStatus.setValue(ALL);
        fromDate.setEditable(false);
        toDate.setEditable(false);
        fromDate.valueProperty().addListener((observable, before, after) -> refresh());
        toDate.valueProperty().addListener((observable, before, after) -> refresh());
        paymentStatus.valueProperty().addListener((observable, before, after) -> refresh());

        FinanceTable.column(financeTable, "Event Title", 185, row -> row.title());
        FinanceTable.column(financeTable, "Event Date", 111, row -> row.date());
        FinanceTable.column(financeTable, "Budget", 101, Row::budget);
        FinanceTable.column(financeTable, "Paid Amount", 104, row -> row.costs().clientPaid());
        FinanceTable.column(financeTable, "Remaining Balance", 141, Row::remaining);
        FinanceTable.column(financeTable, "Total Expenses", 119, row -> row.expenses());
        FinanceTable.column(financeTable, "Net Profit", 105, Row::profit);
        FinanceTable.column(financeTable, "Payment Status", 116, Row::paymentStatus);
        FinanceTable.fit(financeTable);
        FinanceTable.empty(financeTable, "No financial records match your filters.");

        FinanceTable.column(topTable, "Rank", 62, Ranked::rank);
        FinanceTable.column(topTable, "Event Name", 180, item -> item.row().title());
        FinanceTable.column(topTable, "Event Date", 130, item -> item.row().date());
        FinanceTable.column(topTable, "Net Profit", 140, item -> item.row().profit());
        topTable.getColumns().forEach(column -> column.setSortable(false));
        FinanceTable.fit(topTable);
        FinanceTable.empty(topTable, "No profitable events match your filters.");
    }

    void configure(Navigation navigation, Scene scene, BooleanSupplier active) {
        this.navigation = navigation;
        this.scene = scene;
        this.active = active;
    }

    void reload() {
        var actor = navigation.currentUser();
        int token = ++request;
        snapshot = List.of();
        loadError = "Loading financial records…";
        refresh();
        navigation.manage(scene, () -> dao.loadManagerFinance(actor), rows -> {
            if (token != request || !active.getAsBoolean()) return;
            snapshot = rows;
            loadError = "";
            refresh();
        }, error -> {
            if (token != request || !active.getAsBoolean()) return;
            loadError = error;
            refresh();
        });
    }

    @FXML
    private void reset() {
        fromDate.setValue(null);
        toDate.setValue(null);
        paymentStatus.setValue(ALL);
    }

    void refresh() {
        LocalDate from = fromDate.getValue();
        LocalDate to = toDate.getValue();
        boolean invalid = from != null && to != null && from.isAfter(to);
        filterError.setText(invalid ? "From Date must be on or before To Date." : loadError);
        filterError.setVisible(invalid || !loadError.isEmpty());
        filterError.setManaged(invalid || !loadError.isEmpty());
        String status = paymentStatus.getValue();
        List<Row> rows = invalid ? List.of() : snapshot.stream()
                .filter(row -> FinancialData.dateMatches(row.date(), from, to))
                .filter(row -> status == null || ALL.equals(status) || status.equals(row.paymentStatus()))
                .sorted(Comparator.comparing(row -> row.date())).toList();

        var totals = FinancialData.persistedTotals(rows);
        totalRevenue.setText(Money.format(totals.revenue()));
        totalExpenses.setText(Money.format(totals.expenses()));
        netProfit.setText(Money.format(totals.profit()));
        netProfit.getStyleClass().removeAll("finance-positive", "finance-negative");
        if (totals.profit().signum() != 0) {
            netProfit.getStyleClass().add(totals.profit().signum() < 0 ? "finance-negative" : "finance-positive");
        }
        outstanding.setText(Money.format(totals.netRemaining()));
        financeTable.getItems().setAll(rows);
        financeTable.sort();
        var ranked = rows.stream().filter(row -> row.profit().signum() > 0)
                .sorted(Comparator.comparing(Row::profit).reversed()
                        .thenComparing(row -> row.title())).limit(5).toList();
        topTable.getItems().clear();
        for (int index = 0; index < ranked.size(); index++) {
            topTable.getItems().add(new Ranked(index + 1, ranked.get(index)));
        }
        setMonthly(monthlyChart, FinancialData.persistedMonths(rows), DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH));
        paymentChart.getData().clear();
        paymentLegend.getChildren().clear();
        for (String category : STATUSES) {
            long count = rows.stream().filter(row -> row.paymentStatus().equals(category)).count();
            paymentChart.getData().add(new PieChart.Data(category, count));
            Label legend = new Label();
            StatusBadgeCell.styleBadge(legend, category);
            legend.setText(category + " · " + count);
            paymentLegend.getChildren().add(legend);
        }
        noPaymentData.setVisible(rows.isEmpty());
    }

    static void setMonthly(BarChart<String, Number> chart, List<FinancialData.Month> months,
                           DateTimeFormatter formatter) {
        var revenue = new XYChart.Series<String, Number>();
        revenue.setName("Revenue");
        var expenses = new XYChart.Series<String, Number>();
        expenses.setName("Expenses");
        for (var month : months) {
            String label = formatter.format(month.month());
            revenue.getData().add(new XYChart.Data<>(label, month.totals().revenue()));
            expenses.getData().add(new XYChart.Data<>(label, month.totals().expenses()));
        }
        chart.getData().setAll(List.of(revenue, expenses));
    }
}
