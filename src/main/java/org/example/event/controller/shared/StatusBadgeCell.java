package org.example.event.controller.shared;

import javafx.scene.control.Label;
import javafx.scene.control.TableCell;

import java.util.Locale;

public final class StatusBadgeCell<T> extends TableCell<T, String> {
    private final Label badge = new Label();

    public StatusBadgeCell() {
        getStyleClass().add("event-status-cell");
    }

    @Override
    protected void updateItem(String status, boolean empty) {
        super.updateItem(status, empty);
        if (empty || status == null || status.isBlank()) {
            setGraphic(null);
            return;
        }
        styleBadge(badge, status);
        setGraphic(badge);
    }

    public static void styleBadge(Label badge, String status) {
        String statusClass = status.strip().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        badge.setMaxSize(Label.USE_PREF_SIZE, Label.USE_PREF_SIZE);
        badge.setText(status);
        badge.getStyleClass().setAll("label", "event-status-badge", "event-status-" + statusClass);
    }
}
