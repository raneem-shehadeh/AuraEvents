package org.example.event.controller.manager;

import javafx.fxml.FXML;
import javafx.print.PageOrientation;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import org.example.event.util.ApplicationData;
import org.example.event.util.ReportsData;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ReportsController {
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("dd MMM uuuu, HH:mm", Locale.ENGLISH);
    private static final ReportsData.EventChoice ALL_EVENTS = new ReportsData.EventChoice(null, "All Events");

    @FXML private ComboBox<ReportsData.Type> reportType;
    @FXML private DatePicker fromDate;
    @FXML private DatePicker toDate;
    @FXML private ComboBox<ReportsData.EventChoice> eventFilter;
    @FXML private VBox eventField;
    @FXML private Label dateHint;
    @FXML private Label filterError;
    @FXML private Label resultTitle;
    @FXML private Label resultMeta;
    @FXML private Label outputMessage;
    @FXML private Button printButton;
    @FXML private Button exportButton;
    @FXML private TableView<List<Object>> reportTable;

    private ApplicationData data;
    private ReportsData.Type generatedType;
    private LocalDateTime generatedAt;

    @FXML
    private void initialize() {
        fromDate.setEditable(false);
        toDate.setEditable(false);
        reportType.getItems().setAll(ReportsData.Type.values());
        reportType.valueProperty().addListener((observable, previous, type) -> {
            filterError(false);
            refreshEventChoices();
        });
        fromDate.valueProperty().addListener((obs, before, after) -> filterError(false));
        toDate.valueProperty().addListener((obs, before, after) -> filterError(false));
        reportType.getSelectionModel().selectFirst();
        FinanceTable.fit(reportTable);
        FinanceTable.empty(reportTable, "Generate a report to see results.");
    }

    void configure(ApplicationData data) {
        this.data = data;
        refreshEventChoices();
    }

    void refreshEventChoices() {
        var type = reportType.getValue();
        boolean applicable = type != null && type.allowsEvent();
        eventField.setManaged(applicable);
        eventField.setVisible(applicable);
        dateHint.setText(type != null && type.usesSaleDate() ? "Date filters apply to ticket sales."
                : "Date filters apply to event dates.");
        if (data == null || !applicable) return;
        var selected = eventFilter.getValue();
        var choices = new ArrayList<ReportsData.EventChoice>();
        choices.add(ALL_EVENTS);
        choices.addAll(ReportsData.eventChoices(data, type));
        eventFilter.getItems().setAll(choices);
        eventFilter.setValue(selected == null ? ALL_EVENTS : choices.stream()
                .filter(choice -> java.util.Objects.equals(choice.key(), selected.key())).findFirst().orElse(ALL_EVENTS));
    }

    @FXML
    private void generate() {
        var type = reportType.getValue();
        LocalDate from = fromDate.getValue();
        LocalDate to = toDate.getValue();
        if (from != null && to != null && from.isAfter(to)) {
            filterError(true);
            return;
        }
        filterError(false);
        message("", false);
        var choice = type.allowsEvent() ? eventFilter.getValue() : null;
        var records = ReportsData.generate(data, type, from, to, choice == null ? null : choice.key());
        generatedType = type;
        generatedAt = LocalDateTime.now();
        reportTable.getSortOrder().clear();
        reportTable.getColumns().clear();
        for (int i = 0; i < type.columns().size(); i++) {
            int index = i;
            String header = type.columns().get(i);
            double width = switch (header) {
                case "Event Title", "Employee Name", "Client Name", "Venue Name" -> 165;
                case "Remaining Balance", "Outstanding Balance", "Total Venue Income" -> 131;
                case "Payment Status", "Total Revenue" -> 110;
                case "Event Date", "Total Expenses", "Ticket Revenue" -> 105;
                case "Budget", "Paid Amount", "Net Profit" -> 90;
                default -> 100;
            };
            FinanceTable.column(reportTable, header, width, row -> row.get(index));
        }
        FinanceTable.resize(reportTable);
        reportTable.getItems().setAll(records);
        reportTable.scrollTo(0);
        FinanceTable.empty(reportTable, "No records match this report and date range.");
        resultTitle.setText(type.toString());
        String dates = from == null && to == null ? "All dates"
                : (from == null ? "Any start date" : FinanceTable.text(from)) + " to "
                + (to == null ? "Any end date" : FinanceTable.text(to));
        resultMeta.setText("Generated " + TIMESTAMP.format(generatedAt) + "  ·  " + dates + "  ·  "
                + records.size() + (records.size() == 1 ? " record" : " records")
                + (choice == null || choice.key() == null ? "" : "  ·  " + choice.title()));
        exportButton.setDisable(records.isEmpty());
        printButton.setDisable(records.isEmpty());
    }

    @FXML
    private void reset() {
        reportType.getSelectionModel().selectFirst();
        fromDate.setValue(null);
        toDate.setValue(null);
        eventFilter.setValue(ALL_EVENTS);
        filterError(false);
        message("", false);
        generatedType = null;
        generatedAt = null;
        reportTable.getItems().clear();
        reportTable.getColumns().clear();
        resultTitle.setText("Report Results");
        resultMeta.setText("");
        printButton.setDisable(true);
        exportButton.setDisable(true);
        FinanceTable.empty(reportTable, "Generate a report to see results.");
    }

    @FXML
    private void export() {
        if (generatedType == null || reportTable.getItems().isEmpty()) return;
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export Aura Events Report");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        String slug = generatedType.toString().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        chooser.setInitialFileName(slug + "-" + generatedAt.toLocalDate() + ".csv");
        var destination = chooser.showSaveDialog(reportTable.getScene().getWindow());
        if (destination == null) return;
        try {
            ReportOutput.csv(destination.toPath(), generatedType.columns(), List.copyOf(reportTable.getItems()));
            message("Exported " + reportTable.getItems().size() + " records to " + destination.getName() + ".", false);
        } catch (IOException | SecurityException exception) {
            message("The report could not be exported. Choose another location and try again.", true);
        }
    }

    @FXML
    private void print() {
        if (generatedType == null || reportTable.getItems().isEmpty()) return;
        PrinterJob job = null;
        try {
            job = PrinterJob.createPrinterJob();
            if (job == null) {
                message("No printer is available.", true);
                return;
            }
            if (!job.showPrintDialog(reportTable.getScene().getWindow())) {
                job.cancelJob();
                message("Printing cancelled.", false);
                return;
            }
            var settings = job.getJobSettings();
            var layout = settings.getPageLayout();
            if (generatedType.columns().size() > 6) {
                layout = job.getPrinter().createPageLayout(layout.getPaper(), PageOrientation.LANDSCAPE,
                        Printer.MarginType.DEFAULT);
            }
            var pages = ReportOutput.pages(generatedType.toString(), resultMeta.getText(), generatedType.columns(),
                    List.copyOf(reportTable.getItems()), layout.getPrintableWidth(), layout.getPrintableHeight());
            for (VBox page : pages) {
                if (!job.printPage(layout, page)) {
                    job.cancelJob();
                    message("Printing stopped before the report was sent.", true);
                    return;
                }
            }
            if (job.endJob()) {
                message("Report sent to the printer.", false);
            } else {
                message("The printer could not complete the job.", true);
            }
        } catch (RuntimeException exception) {
            if (job != null) job.cancelJob();
            message("Printing is unavailable. Check the printer settings and try again.", true);
        }
    }

    private void filterError(boolean visible) {
        filterError.setText("From Date must be on or before To Date.");
        filterError.setVisible(visible);
        filterError.setManaged(visible);
    }

    private void message(String text, boolean error) {
        outputMessage.setText(text);
        outputMessage.getStyleClass().setAll("label", error ? "client-form-error" : "finance-feedback");
        outputMessage.setVisible(!text.isBlank());
        outputMessage.setManaged(!text.isBlank());
    }
}
