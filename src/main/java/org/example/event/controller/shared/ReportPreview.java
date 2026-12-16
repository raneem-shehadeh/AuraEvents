package org.example.event.controller.shared;

import javafx.concurrent.Task;
import javafx.geometry.Pos;
import javafx.scene.control.*;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;
import javafx.stage.Window;
import net.sf.jasperreports.engine.JasperPrint;
import net.sf.jasperreports.engine.JasperPrintManager;
import net.sf.jasperreports.export.SimpleExporterInput;
import net.sf.jasperreports.export.SimpleOutputStreamExporterOutput;
import net.sf.jasperreports.pdf.JRPdfExporter;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class ReportPreview {
    private final JasperPrint report;
    private final Dialog<ButtonType> dialog;
    private final ImageView image = new ImageView();
    private final Label position = new Label();
    private final Label feedback = new Label();
    private final Button previous = button("Previous");
    private final Button next = button("Next");
    private final Button export = button("Export PDF");
    private final Button print = button("Print");
    private int page;

    private ReportPreview(Window owner, String title, JasperPrint report, String filename) {
        this.report = report;
        dialog = ManagementDialogs.open(owner, title, ButtonType.CLOSE);
        dialog.setResizable(true);
        var pane = dialog.getDialogPane();
        boolean landscape = report.getPageWidth() > report.getPageHeight();
        if (landscape) {
            var screen = javafx.stage.Screen.getScreensForRectangle(
                    owner.getX(), owner.getY(), owner.getWidth(), owner.getHeight()).getFirst().getVisualBounds();
            pane.setPrefWidth(Math.min(820, screen.getWidth() - 40));
        } else {
            pane.setPrefWidth(Math.min(900, owner.getWidth() - 40));
        }
        double height = landscape ? report.getPageHeight() + 24
                : Math.max(250, Math.min(710, owner.getHeight() - 155));
        image.setPreserveRatio(true);
        var paper = new StackPane(image);
        var scroll = new ScrollPane(paper);
        scroll.getStyleClass().add("report-preview-scroll");
        scroll.setFitToWidth(true);
        scroll.setPannable(true);
        scroll.setPrefViewportHeight(height);
        VBox.setVgrow(scroll, javafx.scene.layout.Priority.ALWAYS);
        var zoom = new ComboBox<Integer>();
        zoom.getItems().addAll(60, 80, 100, 125, 150, 200);
        zoom.setConverter(new javafx.util.StringConverter<>() {
            @Override public String toString(Integer value) { return value + "%"; }
            @Override public Integer fromString(String value) { return Integer.valueOf(value.replace("%", "")); }
        });
        zoom.setValue(landscape ? 100 : 80);
        zoom.getStyleClass().add("report-filter-choice");
        image.fitWidthProperty().bind(javafx.beans.binding.Bindings.createDoubleBinding(
                () -> zoom.getValue() * report.getPageWidth() / 100.0, zoom.valueProperty()));
        previous.setOnAction(event -> showPage(page - 1));
        next.setOnAction(event -> showPage(page + 1));
        export.setOnAction(event -> export(filename));
        print.setOnAction(event -> run(() -> print(report),
                sent -> feedback.setText(sent ? "Report sent to the printer." : "Printing cancelled."),
                "Printing failed. Check your printer settings and try again."));
        var controls = new HBox(8, previous, position, next, new Label("Zoom"), zoom, export, print);
        controls.setAlignment(Pos.CENTER);
        feedback.setWrapText(true);
        pane.setContent(new VBox(10, controls, scroll, feedback));
    }

    public static void show(Window owner, String title, JasperPrint report) {
        show(owner, title, report, title.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                + "-" + LocalDate.now() + ".pdf");
    }

    public static void show(Window owner, String title, JasperPrint report, String filename) {
        var preview = new ReportPreview(owner, title, report, filename);
        preview.dialog.show();
        preview.showPage(0);
    }

    private void showPage(int index) {
        run(() -> pagePng(report, index), bytes -> {
            page = index;
            image.setImage(new Image(new ByteArrayInputStream(bytes)));
        }, "This report page could not be displayed.");
    }

    private void export(String filename) {
        var path = choosePdf(dialog.getDialogPane().getScene().getWindow(), filename);
        if (path != null) run(() -> {
            exportPdf(report, path);
            return path.getFileName();
        }, name -> feedback.setText("Saved " + name + "."), "The PDF could not be saved.");
    }

    public static Path choosePdf(Window owner, String filename) {
        var chooser = new FileChooser();
        chooser.setTitle("Export PDF");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("PDF files", "*.pdf"));
        chooser.setInitialFileName(filename);
        var file = chooser.showSaveDialog(owner);
        return file == null ? null : file.toPath();
    }

    public static boolean print(JasperPrint report) throws net.sf.jasperreports.engine.JRException {
        return JasperPrintManager.printReport(report, true);
    }

    public static void exportPdf(JasperPrint report, Path path) throws Exception {
        var exporter = new JRPdfExporter();
        exporter.setExporterInput(new SimpleExporterInput(report));
        // Finish rendering the PDF before opening the destination.
        var pdf = new ByteArrayOutputStream();
        exporter.setExporterOutput(new SimpleOutputStreamExporterOutput(pdf));
        exporter.exportReport();
        Files.write(path, pdf.toByteArray());
    }

    public static byte[] pagePng(JasperPrint report, int index) throws Exception {
        var rendered = JasperPrintManager.printPageToImage(report, index, 2f);
        var png = new ByteArrayOutputStream();
        if (!ImageIO.write((BufferedImage) rendered, "png", png)) throw new IOException("PNG writer unavailable");
        return png.toByteArray();
    }

    private <T> void run(Callable<T> action, Consumer<T> success, String error) {
        feedback.setText("");
        setBusy(true);
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return action.call(); }
        };
        task.setOnSucceeded(event -> {
            success.accept(task.getValue());
            setBusy(false);
        });
        task.setOnFailed(event -> {
            feedback.setText(error);
            setBusy(false);
        });
        var worker = new Thread(task, "aura-report-preview");
        worker.setDaemon(true);
        worker.start();
    }

    private void setBusy(boolean busy) {
        int pages = report.getPages().size();
        position.setText("Page " + (page + 1) + " of " + pages);
        previous.setDisable(busy || page == 0);
        next.setDisable(busy || page >= pages - 1);
        export.setDisable(busy);
        print.setDisable(busy);
    }

    private static Button button(String text) {
        var button = new Button(text);
        button.getStyleClass().add(text.equals("Export PDF") ? "client-dialog-primary" : "client-dialog-secondary");
        return button;
    }
}
