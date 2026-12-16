package org.example.event.controller.shared;

import org.example.event.util.Navigation;


import javafx.beans.binding.Bindings;
import javafx.fxml.FXML;
import javafx.geometry.Rectangle2D;
import javafx.scene.Group;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.ImageView;
import javafx.scene.layout.StackPane;
import javafx.scene.shape.SVGPath;


public class LoginController {
    private Navigation navigation;

    public void setNavigation(Navigation navigation) { this.navigation = navigation; }

    private static final Rectangle2D MARBLE = new Rectangle2D(0, 0, 1000, 935);
    private static final String HIDDEN_PASSWORD_ICON =
            "M3 3l18 18-1.4 1.4-3.2-3.2A11.8 11.8 0 0 1 12 20C7 20 2.7 16.9 1 12"
            + "a12.2 12.2 0 0 1 4-5.1L1.6 3.4 3 2v1zm5.1 7.1A4.5 4.5 0 0 0 14 16l-5.9-5.9z"
            + "M12 4c5 0 9.3 3.1 11 8a12.4 12.4 0 0 1-3.5 4.9l-2.8-2.8A5 5 0 0 0 10 7.3L7.7 5"
            + "A12 12 0 0 1 12 4z";

    @FXML
    private StackPane loginScreen;

    @FXML
    private ImageView loginBackground;

    @FXML
    private Group loginContent;

    @FXML
    private TextField userId;

    @FXML
    private PasswordField password;

    @FXML
    private TextField visiblePassword;

    @FXML
    private ToggleButton passwordToggle;

    @FXML
    private SVGPath passwordEye;

    @FXML
    private Label loginError;

    private String showPasswordIcon;

    @FXML
    private void initialize() {
        double aspectRatio = MARBLE.getWidth() / MARBLE.getHeight();
        loginBackground.setViewport(MARBLE);
        loginBackground.fitWidthProperty().bind(Bindings.max(loginScreen.widthProperty(),
                loginScreen.heightProperty().multiply(aspectRatio)));
        loginBackground.xProperty().bind(loginScreen.widthProperty().subtract(loginBackground.fitWidthProperty()).divide(2));
        loginBackground.yProperty().bind(loginScreen.heightProperty()
                .subtract(loginBackground.fitWidthProperty().divide(aspectRatio)).divide(2));

        var scale = Bindings.createDoubleBinding(() -> {
            var bounds = loginContent.getLayoutBounds();
            return Math.max(0.01, Math.min(1.22, Math.min((loginScreen.getWidth() - 24) / bounds.getWidth(),
                    (loginScreen.getHeight() - 24) / bounds.getHeight())));
        }, loginScreen.widthProperty(), loginScreen.heightProperty(), loginContent.layoutBoundsProperty());
        loginContent.scaleXProperty().bind(scale);
        loginContent.scaleYProperty().bind(scale);

        userId.setTextFormatter(new TextFormatter<>(change ->
                change.getControlNewText().matches("[0-9]{0,10}") ? change : null));
        visiblePassword.textProperty().bindBidirectional(password.textProperty());
        userId.textProperty().addListener((observable, previous, current) -> loginError.setText(""));
        password.textProperty().addListener((observable, previous, current) -> loginError.setText(""));
        showPasswordIcon = passwordEye.getContent();
    }

    @FXML
    private void togglePassword() {
        boolean showPassword = passwordToggle.isSelected();
        TextField previous = showPassword ? password : visiblePassword;
        TextField current = showPassword ? visiblePassword : password;
        int anchor = previous.getAnchor();
        int caret = previous.getCaretPosition();
        previous.setVisible(false);
        current.setVisible(true);
        current.requestFocus();
        current.selectRange(anchor, caret);
        passwordEye.setContent(showPassword ? HIDDEN_PASSWORD_ICON : showPasswordIcon);
        passwordToggle.setAccessibleText(showPassword ? "Hide password" : "Show password");
    }

    private boolean signingIn;

    public void showMessage(String message) {
        loginError.setText(message);
    }

    @FXML
    private void login() {
        if (signingIn) return;
        String enteredId = userId.getText();
        String enteredPassword = password.getText();
        if (enteredId.isEmpty() || enteredPassword.isBlank()) {
            loginError.setText("Enter your ID and password.");
            return;
        }
        signingIn = true;
        loginError.setText("");
        navigation.signIn(userId.getScene(), enteredId, enteredPassword, error -> {
            signingIn = false;
            password.clear();
            if (!error.isEmpty()) {
                (passwordToggle.isSelected() ? visiblePassword : password).requestFocus();
            }
            loginError.setText(error);
        });
    }
}
