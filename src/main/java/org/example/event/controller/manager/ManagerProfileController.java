package org.example.event.controller.manager;

import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.example.event.model.User;
import org.example.event.model.Employee;
import org.example.event.util.ApplicationData;

import java.util.function.Consumer;

public final class ManagerProfileController {
    @FXML private TextField firstNameField, lastNameField, emailField, usernameField, phoneField;
    @FXML private ComboBox<String> roleComboBox;
    @FXML private Label feedback;

    private ApplicationData data;
    private Integer userId;
    private Consumer<String> onNameChanged;

    public void configure(ApplicationData data, User user, Consumer<String> onNameChanged) {
        this.data = data;
        this.userId = user.employeeKey();
        this.onNameChanged = onNameChanged;
        usernameField.setEditable(false);
        roleComboBox.setDisable(true);
        reset();
    }

    @FXML private void reset() {
        Employee current = data.staff(userId);
        firstNameField.setText(current.firstName());
        lastNameField.setText(current.lastName());
        emailField.setText(current.email());
        phoneField.setText(current.phone());
        usernameField.setText(current.id());
        roleComboBox.setValue(current.role());
        feedback.setText("");
    }

    @FXML private void save() {
        Employee current = data.staff(userId);
        String first = firstNameField.getText().strip();
        String last = lastNameField.getText().strip();
        String email = emailField.getText().strip();
        String phone = phoneField.getText().strip();
        String error = data.profileError(current, first, last, email, phone);
        feedback.getStyleClass().setAll("label", error.isEmpty() ? "employee-feedback-success" : "client-form-error");
        if (!error.isEmpty()) {
            feedback.setText(error);
            return;
        }
        data.saveProfile(current, first, last, email, phone);
        onNameChanged.accept(data.staff(userId).fullName());
        feedback.setText("Profile saved.");
    }
}
