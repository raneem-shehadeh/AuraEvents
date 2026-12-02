package org.example.event.controller.shared;

import javafx.fxml.FXML;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import org.example.event.model.Role;

public final class LegacySignupController {
    @FXML private ComboBox<Role> roleComboBox;
    @FXML private TextField passwordField;
    @FXML private TextField passwordTextField;
    @FXML private TextField verifyPasswordField;
    @FXML private TextField verifyPasswordTextField;
    @FXML private ToggleButton passToggleBtn;
    @FXML private ToggleButton verifyPassToggleBtn;

    @FXML
    private void initialize() {
        roleComboBox.getItems().setAll(Role.values());
        bindPassword(passwordField, passwordTextField, passToggleBtn);
        bindPassword(verifyPasswordField, verifyPasswordTextField, verifyPassToggleBtn);
    }

    private static void bindPassword(TextField hidden, TextField visible, ToggleButton toggle) {
        visible.textProperty().bindBidirectional(hidden.textProperty());
        visible.visibleProperty().bind(toggle.selectedProperty());
        hidden.visibleProperty().bind(toggle.selectedProperty().not());
    }
}
