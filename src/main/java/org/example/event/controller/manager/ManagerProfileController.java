package org.example.event.controller.manager;

import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import org.example.event.model.ManagerProfile;
import org.example.event.model.User;
import org.example.event.util.ApplicationData;

import java.util.function.Consumer;

public final class ManagerProfileController {
    @FXML private TextField firstNameField;
    @FXML private TextField lastNameField;
    @FXML private TextField emailField;
    @FXML private TextField usernameField;
    @FXML private TextField phoneField;
    @FXML private TextField addressField;
    @FXML private ComboBox<String> departmentComboBox;
    @FXML private ComboBox<String> roleComboBox;
    @FXML private Label feedback;

    private ApplicationData data;
    private Consumer<String> onNameChanged;

    void configure(ApplicationData data, User manager, Consumer<String> onNameChanged) {
        this.data = data;
        this.onNameChanged = onNameChanged;
        ManagerProfile profile = data.managerProfile();
        firstNameField.setText(profile.firstName());
        lastNameField.setText(profile.lastName());
        emailField.setText(profile.email());
        phoneField.setText(profile.phone());
        addressField.setText(profile.address());
        usernameField.setText(manager.id());
        usernameField.setEditable(false);
        departmentComboBox.getItems().setAll("Operations", "Events", "Administration");
        departmentComboBox.setValue(profile.department());
        roleComboBox.setValue("Manager");
        roleComboBox.setDisable(true);
    }

    @FXML
    private void save() {
        ManagerProfile profile = new ManagerProfile(firstNameField.getText().strip(), lastNameField.getText().strip(),
                emailField.getText().strip(), phoneField.getText().strip(), departmentComboBox.getValue(),
                addressField.getText().strip());
        if (profile.firstName().isEmpty() || profile.lastName().isEmpty()
                || !profile.email().matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")
                || !profile.phone().matches("\\+?[0-9 ()-]{7,20}")) {
            feedback.getStyleClass().setAll("label", "client-form-error");
            feedback.setText("Enter your name and a valid email address and phone number.");
            return;
        }
        data.setManagerProfile(profile);
        onNameChanged.accept(profile.fullName());
        feedback.getStyleClass().setAll("label");
        feedback.setText("Profile saved.");
    }
}
