package org.example.event.controller.shared;

import org.example.event.util.Navigation;
import javafx.event.ActionEvent;
import javafx.scene.Scene;


import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.paint.Color;
import javafx.stage.Modality;
import javafx.stage.StageStyle;
import javafx.stage.Window;
import java.util.concurrent.Callable;
import java.util.function.Supplier;

public final class ManagementDialogs {
    public static <T> Dialog<T> open(Window ownerWindow, String title, ButtonType primary, ButtonType... secondary) {
        Dialog<T> dialog = new Dialog<>();
        dialog.initOwner(ownerWindow);
        dialog.initModality(Modality.WINDOW_MODAL);
        dialog.initStyle(StageStyle.TRANSPARENT);
        dialog.setTitle(title);
        dialog.setHeaderText(title);
        var pane = dialog.getDialogPane();
        pane.getStyleClass().add("client-dialog");
        pane.getStylesheets().add(Navigation.resource("css/aura-events.css").toExternalForm());
        pane.setPrefWidth(420);
        pane.getButtonTypes().setAll(primary);
        pane.getButtonTypes().addAll(secondary);
        pane.lookupButton(primary).getStyleClass().add("client-dialog-primary");
        for (ButtonType button : secondary) {
            pane.lookupButton(button).getStyleClass().add("client-dialog-secondary");
        }
        dialog.setOnShown(event -> {
            pane.getScene().setFill(Color.TRANSPARENT);
            var owner = dialog.getOwner();
            dialog.setX(owner.getX() + (owner.getWidth() - dialog.getWidth()) / 2);
            dialog.setY(owner.getY() + (owner.getHeight() - dialog.getHeight()) / 2);
        });
        return dialog;
    }

    public static void blocked(Window owner, String title, String message) {
        Dialog<ButtonType> dialog = open(owner, title, ButtonType.CLOSE);
        Label feedback = new Label(message);
        feedback.setWrapText(true);
        feedback.getStyleClass().add("client-form-error");
        dialog.getDialogPane().setContent(feedback);
        dialog.showAndWait();
    }

    public static GridPane fields() {
        GridPane grid = new GridPane();
        grid.getStyleClass().add("client-fields");
        grid.setHgap(12);
        grid.setVgap(6);
        ColumnConstraints values = new ColumnConstraints();
        values.setHgrow(Priority.ALWAYS);
        grid.getColumnConstraints().setAll(new ColumnConstraints(100), values);
        return grid;
    }

    public static <T> void saveAsync(Dialog<T> dialog, ButtonType primary, Label feedback,
                                     Scene scene, Navigation navigation, Supplier<Callable<T>> prepare) {
        var pane = dialog.getDialogPane();
        var save = pane.lookupButton(primary);
        dialog.setResultConverter(button -> null);
        save.addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            if (save.isDisabled()) return;
            Callable<T> operation;
            try {
                operation = prepare.get();
            } catch (IllegalArgumentException invalid) {
                feedback.setText(invalid.getMessage());
                return;
            }
            feedback.setText("");
            pane.getButtonTypes().forEach(button -> pane.lookupButton(button).setDisable(true));
            dialog.setOnCloseRequest(close -> {
                if (save.isDisabled()) close.consume();
            });
            Runnable enable = () -> pane.getButtonTypes().forEach(button -> pane.lookupButton(button).setDisable(false));
            navigation.manage(scene, operation, value -> {
                enable.run();
                dialog.setResult(value);
                dialog.close();
            }, error -> {
                enable.run();
                feedback.setText(error);
                if (navigation.currentUser() == null) dialog.close();
            });
        });
    }

    public static Label value(String text) {
        Label value = new Label(text.isBlank() ? "—" : text);
        value.setWrapText(true);
        value.setMaxWidth(Double.MAX_VALUE);
        value.getStyleClass().add("client-detail-value");
        return value;
    }
}
