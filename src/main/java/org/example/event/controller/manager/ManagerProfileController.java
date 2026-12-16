package org.example.event.controller.manager;

import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.example.event.model.Employee;
import org.example.event.util.Navigation;


public final class ManagerProfileController {
    @FXML private TextField firstNameField, lastNameField, emailField, usernameField, phoneField;
    @FXML private ComboBox<String> roleComboBox;
    @FXML private Label feedback;

    private Navigation navigation;
    private Runnable onSaved;

    public void configure(Navigation navigation, Runnable onSaved) {
        this.navigation = navigation;
        this.onSaved = onSaved;
        org.example.event.util.SchemaValidation.limitText(firstNameField, 100);
        org.example.event.util.SchemaValidation.limitText(lastNameField, 100);
        org.example.event.util.SchemaValidation.limitText(emailField, 100);
        org.example.event.util.SchemaValidation.restrictPhone(phoneField);
        usernameField.setEditable(false);
        roleComboBox.setDisable(true);
        reset();
    }

    @FXML private void reset() {
        Employee current = navigation.profile();
        firstNameField.setText(current.firstName());
        lastNameField.setText(current.lastName());
        emailField.setText(current.email());
        phoneField.setText(current.phone());
        usernameField.setText(current.id());
        roleComboBox.setValue(current.role());
        feedback.setText("");
    }

    @FXML private void save() {
        navigation.saveProfile(firstNameField.getText(), lastNameField.getText(), emailField.getText(),
                phoneField.getText(), error -> {
                    feedback.getStyleClass().setAll("label",
                            error.isEmpty() ? "employee-feedback-success" : "client-form-error");
                    feedback.setText(error.isEmpty() ? "Profile saved." : error);
                    if (error.isEmpty()) onSaved.run();
                });
    }
}
