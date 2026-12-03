package org.example.event.controller.shared;

import javafx.print.PageOrientation;
import javafx.print.Printer;
import javafx.print.PrinterJob;
import javafx.stage.FileChooser;
import javafx.stage.Window;

import java.io.IOException;
import java.util.function.BiConsumer;
import java.util.List;

public final class ReportActions {
    private ReportActions() {}

    public static void export(Window owner, String title, String fileName, List<String> headers,
                              List<List<Object>> rows, BiConsumer<String, Boolean> feedback) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Export " + title);
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV files", "*.csv"));
        chooser.setInitialFileName(fileName);
        var file = chooser.showSaveDialog(owner);
        if (file == null) return;
        try {
            ReportOutput.csv(file.toPath(), headers, rows);
            feedback.accept("Exported " + rows.size() + " records.", false);
        } catch (IOException | SecurityException failure) {
            feedback.accept("The report could not be saved to that location.", true);
        }
    }

    public static void print(Window owner, String title, String metadata, List<String> headers,
                             List<List<Object>> rows, BiConsumer<String, Boolean> feedback) {
        PrinterJob job = null;
        try {
            job = PrinterJob.createPrinterJob();
            if (job == null) {
                feedback.accept("No printer is available.", true);
                return;
            }
            if (!job.showPrintDialog(owner)) {
                job.cancelJob();
                feedback.accept("Printing cancelled.", false);
                return;
            }
            var layout = job.getJobSettings().getPageLayout();
            if (headers.size() > 6) {
                layout = job.getPrinter().createPageLayout(layout.getPaper(), PageOrientation.LANDSCAPE, Printer.MarginType.DEFAULT);
            }
            for (var page : ReportOutput.pages(title, metadata, headers, rows,
                    layout.getPrintableWidth(), layout.getPrintableHeight())) {
                if (!job.printPage(layout, page)) {
                    job.cancelJob();
                    feedback.accept("Printing stopped before the report was sent.", true);
                    return;
                }
            }
            boolean done = job.endJob();
            feedback.accept(done ? "Report sent to the printer." : "The printer could not finish the job.", !done);
        } catch (RuntimeException failure) {
            if (job != null) job.cancelJob();
            feedback.accept("Printing is unavailable. Check printer settings and try again.", true);
        }
    }
}
