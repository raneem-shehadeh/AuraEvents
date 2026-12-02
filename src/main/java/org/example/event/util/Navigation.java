package org.example.event.util;

import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import org.example.event.controller.employee.EmployeeWorkspace;
import org.example.event.controller.manager.ManagerWorkspace;
import org.example.event.controller.shared.LoginController;
import org.example.event.model.User;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;

public final class Navigation {
    private final ApplicationData data = new ApplicationData();
    private final Session session = new Session();

    public static URL resource(String path) {
        return Objects.requireNonNull(Navigation.class.getResource("/org/example/event/view/" + path), path);
    }

    public Parent loadLogin() throws IOException {
        FXMLLoader loader = new FXMLLoader(resource("shared/Login3.fxml"));
        Parent login = loader.load();
        LoginController controller = loader.getController();
        controller.setNavigation(this);
        return login;
    }

    public boolean signIn(Scene scene, String id, String password) throws IOException {
        User user = Authentication.authenticate(id, password, data);
        if (user == null) {
            return false;
        }
        session.signIn(user);
        try {
            switch (user.role()) {
                case MANAGER -> new ManagerWorkspace(scene, session.user(), data, this).show();
                case EMPLOYEE -> new EmployeeWorkspace(scene, session.user(), data, this).show();
                default -> {
                    session.clear();
                    return false;
                }
            }
            return true;
        } catch (IOException | RuntimeException exception) {
            session.clear();
            throw exception;
        }
    }

    public User updateDisplayName(String name) {
        User current = session.user();
        User updated = new User(current.id(), name, current.role(), current.employeeKey());
        session.signIn(updated);
        return updated;
    }

    public void logout(Scene scene) throws IOException {
        Parent login = loadLogin();
        session.clear();
        scene.setRoot(login);
    }
}
