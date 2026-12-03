package org.example.event.controller.shared;

import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

public final class ReportOutput {
    private ReportOutput() {}

    public static void csv(Path path, List<String> headers, List<List<Object>> rows) throws IOException {
        try (var writer = Files.newBufferedWriter(path, StandardCharsets.UTF_8)) {
            writer.write(csvLine(headers));
            for (List<Object> row : rows) {
                writer.write(csvLine(row.stream().map(value -> value instanceof BigDecimal amount
                        ? amount.toPlainString() : value.toString()).toList()));
            }
        }
    }

    private static String csvLine(List<String> fields) {
        return String.join(",", fields.stream().map(value -> {
            if (value.contains(",") || value.contains("\"") || value.contains("\r") || value.contains("\n")) {
                return "\"" + value.replace("\"", "\"\"") + "\"";
            }
            return value;
        }).toList()) + "\r\n";
    }

    public static List<VBox> pages(String title, String metadata, List<String> headers, List<List<Object>> rows,
                            double printableWidth, double printableHeight) {
        List<VBox> pages = new ArrayList<>();
        double cellWidth = (printableWidth - 18) / headers.size();
        VBox page = page(title, metadata, headers, cellWidth, 1);
        pages.add(page);
        double used = page.prefHeight(printableWidth);
        for (List<Object> row : rows) {
            HBox line = line(row.stream().map(FinanceTable::text).toList(), cellWidth, false);
            double height = line.prefHeight(printableWidth) + page.getSpacing();
            if (page.getChildren().size() > 4 && used + height > printableHeight) {
                page = page(title, metadata, headers, cellWidth, pages.size() + 1);
                pages.add(page);
                used = page.prefHeight(printableWidth);
            }
            if (used + height > printableHeight) {
                // Keep exceptionally long records intact by fitting just that record on its page.
                double scale = Math.max(0.01, (printableHeight - used - page.getSpacing()) / line.prefHeight(printableWidth));
                line.setScaleX(scale);
                line.setScaleY(scale);
                double naturalHeight = line.prefHeight(printableWidth);
                line.setTranslateY((naturalHeight * scale - naturalHeight) / 2);
                line.setTranslateX((cellWidth * row.size() * scale - cellWidth * row.size()) / 2);
                height = printableHeight - used;
            }
            page.getChildren().add(line);
            used += height;
        }
        for (VBox result : pages) {
            result.resize(printableWidth, result.prefHeight(printableWidth));
            result.layout();
        }
        return pages;
    }

    private static VBox page(String title, String metadata, List<String> headers, double cellWidth, int number) {
        var page = new VBox(6);
        page.setPadding(new Insets(6));
        page.getChildren().addAll(text("Aura Events", true, 19),
                text(title + "  ·  Page " + number, true, 15), text(metadata, false, 9),
                line(headers, cellWidth, true));
        return page;
    }

    private static HBox line(List<String> values, double width, boolean header) {
        var row = new HBox();
        row.setAlignment(Pos.TOP_LEFT);
        for (String value : values) {
            var content = text(value, header, 9);
            content.setWrappingWidth(width - 8);
            var cell = new VBox(content);
            cell.setPadding(new Insets(3, 4, 3, 4));
            cell.setMinWidth(width);
            cell.setPrefWidth(width);
            cell.setMaxWidth(width);
            HBox.setHgrow(cell, Priority.NEVER);
            row.getChildren().add(cell);
        }
        if (header) {
            row.setBackground(javafx.scene.layout.Background.fill(Color.web("#f5e5e8")));
        }
        return row;
    }

    private static Text text(String value, boolean bold, int size) {
        var text = new Text(value);
        text.setFont(Font.font("System", bold ? FontWeight.BOLD : FontWeight.NORMAL, size));
        text.setFill(Color.web("#573b40"));
        return text;
    }
}
