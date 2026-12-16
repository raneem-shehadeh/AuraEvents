package org.example.event.controller.organizer;

import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.Scene;
import org.example.event.util.Navigation;
import java.util.concurrent.Callable;
import javafx.scene.control.*;
import javafx.scene.layout.GridPane;
import javafx.stage.Window;
import org.example.event.controller.shared.ManagementDialogs;

import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

final class OrganizerDialogs {
    private OrganizerDialogs() {}

    static <T> Optional<T> edit(Window owner, String title, List<String> labels, List<? extends Node> inputs,
                                Supplier<T> saveAction) {
        var save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        Dialog<T> dialog = ManagementDialogs.open(owner, title, save, ButtonType.CANCEL);
        var error = editorContent(dialog, labels, inputs);
        dialog.setResultConverter(button -> null);
        dialog.getDialogPane().lookupButton(save).addEventFilter(ActionEvent.ACTION, action -> {
            action.consume();
            try {
                dialog.setResult(saveAction.get());
                dialog.close();
            } catch (IllegalArgumentException exception) {
                error.setText(exception.getMessage());
            }
        });
        return dialog.showAndWait();
    }

    static <T> Optional<T> editAsync(Scene scene, String title, List<String> labels, List<? extends Node> inputs,
                                     Navigation navigation, Supplier<Callable<T>> prepare) {
        var save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        Dialog<T> dialog = ManagementDialogs.open(scene.getWindow(), title, save, ButtonType.CANCEL);
        var error = editorContent(dialog, labels, inputs);
        ManagementDialogs.saveAsync(dialog, save, error, scene, navigation, prepare);
        return dialog.showAndWait();
    }

    private static Label editorContent(Dialog<?> dialog, List<String> labels, List<? extends Node> inputs) {
        GridPane form = ManagementDialogs.fields();
        form.getStyleClass().add("client-edit-form");
        for (int i = 0; i < labels.size(); i++) {
            Node input = inputs.get(i);
            if (input instanceof ComboBox<?> || input instanceof DatePicker) input.getStyleClass().add("dashboard-picker");
            Label label = new Label(labels.get(i));
            label.setLabelFor(input);
            form.addRow(i, label, input);
        }
        var error = new Label();
        error.getStyleClass().add("client-form-error");
        error.setWrapText(true);
        form.add(error, 0, inputs.size(), 2, 1);
        dialog.getDialogPane().setContent(form);
        return error;
    }

    static void details(Window owner, String title, List<String> labels, List<String> values) {
        Dialog<ButtonType> dialog = ManagementDialogs.open(owner, title, ButtonType.CLOSE);
        var form = ManagementDialogs.fields();
        for (int i = 0; i < labels.size(); i++) {
            form.addRow(i, new Label(labels.get(i)), ManagementDialogs.value(values.get(i)));
        }
        dialog.getDialogPane().setContent(form);
        dialog.showAndWait();
    }
}
