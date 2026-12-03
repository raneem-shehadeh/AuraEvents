package org.example.event.controller.shared;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.Tooltip;
import org.example.event.util.Money;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.Locale;
import java.util.function.Function;

public final class FinanceTable {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH);

    private FinanceTable() {}

    public static String text(Object value) {
        if (value instanceof BigDecimal amount) return Money.format(amount);
        if (value instanceof LocalDate date) return DATE.format(date);
        return value == null ? "" : value.toString();
    }

    public static void empty(TableView<?> table, String message) {
        Label label = new Label(message);
        label.getStyleClass().add("management-empty");
        table.setPlaceholder(label);
    }

    public static <T> void column(TableView<T> table, String title, double width, Function<T, Object> value) {
        if (title.equals("Payment Status")) {
            TableColumn<T, String> column = new TableColumn<>(title);
            column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(text(value.apply(cell.getValue()))));
            column.setCellFactory(ignored -> new StatusBadgeCell<>());
            column.setMinWidth(width);
            column.setPrefWidth(width);
            table.getColumns().add(column);
            return;
        }
        TableColumn<T, Object> column = new TableColumn<>(title);
        column.setMinWidth(width);
        column.setPrefWidth(width);
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(value.apply(cell.getValue())));
        column.setComparator(FinanceTable::compare);
        column.setCellFactory(ignored -> new TableCell<>() {
            private final Tooltip fullText = new Tooltip();

            @Override
            protected void updateItem(Object item, boolean empty) {
                super.updateItem(item, empty);
                getStyleClass().removeAll("finance-positive", "finance-negative");
                setText(empty ? null : text(item));
                if (!empty && (item instanceof String || item instanceof BigDecimal)) {
                    fullText.setText(getText());
                    setTooltip(fullText);
                } else {
                    setTooltip(null);
                }
                if (!empty && title.equals("Net Profit") && item instanceof BigDecimal amount && amount.signum() != 0) {
                    getStyleClass().add(amount.signum() < 0 ? "finance-negative" : "finance-positive");
                }
            }
        });
        table.getColumns().add(column);
    }

    public static void fit(TableView<?> table) {
        table.widthProperty().addListener((observable, previous, width) -> resize(table));
    }

    public static void resize(TableView<?> table) {
        if (table.getColumns().isEmpty()) return;
        double minimum = table.getColumns().stream().mapToDouble(TableColumn::getMinWidth).sum();
        double extra = Math.max(0, table.getWidth() - minimum - 20);
        var flexible = table.getColumns().stream().filter(column -> !column.getText().equals("Rank")).toList();
        double flexibleWidth = flexible.stream().mapToDouble(TableColumn::getMinWidth).sum();
        for (var column : flexible) {
            column.setPrefWidth(column.getMinWidth() + extra * column.getMinWidth() / flexibleWidth);
        }
    }

    private static int compare(Object left, Object right) {
        if (left instanceof BigDecimal amount && right instanceof BigDecimal other) return amount.compareTo(other);
        if (left instanceof Number number && right instanceof Number other) return Long.compare(number.longValue(), other.longValue());
        if (left instanceof LocalDate date && right instanceof LocalDate other) return date.compareTo(other);
        return Comparator.nullsFirst(String.CASE_INSENSITIVE_ORDER).compare(text(left), text(right));
    }
}
