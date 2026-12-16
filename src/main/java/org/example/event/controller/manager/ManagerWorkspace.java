package org.example.event.controller.manager;

import org.example.event.controller.shared.EventsController;
import org.example.event.model.User;
import org.example.event.util.Navigation;

import javafx.css.PseudoClass;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.BorderPane;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ManagerWorkspace {
    private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
    private static final Logger LOGGER = Logger.getLogger(ManagerWorkspace.class.getName());
    private static final Map<String, String> VIEWS = Map.of(
            "Dashboard", "ManagerDashboard.fxml",
            "Employees", "Employees.fxml",
            "Events", "Events.fxml",
            "Calendar", "Calendar.fxml",
            "Clients", "Clients.fxml",
            "Finance", "Finance.fxml",
            "Reports", "Reports.fxml",
            "My Profile", "MyProfile.fxml");

    private final Scene scene;
    private final Navigation navigation;
    private final ManagerDashboardController dashboardController;
    private final ScrollPane content = new ScrollPane();
    private final Map<String, Parent> pages = new HashMap<>();
    private FinanceController financeController;
    private Button activeButton;

    public ManagerWorkspace(Scene scene, User manager, Navigation navigation) throws IOException {
        this.scene = scene;
        this.navigation = navigation;
        FXMLLoader dashboard = new FXMLLoader(Navigation.resource("manager/" + VIEWS.get("Dashboard")));
        pages.put("Dashboard", dashboard.load());
        ManagerDashboardController controller = dashboardController = dashboard.getController();
        controller.showManager(manager);
    }

    public void show() throws IOException {
        AnchorPane sidebar = FXMLLoader.load(Navigation.resource("manager/ManagerSidebar.fxml"));
        for (var child : sidebar.getChildren()) {
            if (child instanceof Button button) {
                if (button.getText().equals("Log Out")) {
                    button.setOnAction(event -> showLogin());
                } else {
                    button.setOnAction(event -> navigate(button));
                    if (button.getText().equals("Dashboard")) {
                        navigate(button);
                    }
                }
            }
        }

        content.getStyleClass().add("manager-content");
        content.setFitToWidth(true);
        content.setFitToHeight(true);
        BorderPane shell = new BorderPane(content);
        shell.setLeft(sidebar);
        shell.getStylesheets().add(Navigation.resource("css/aura-events.css").toExternalForm());
        scene.setRoot(shell);
    }

    private void showLogin() {
        try {
            navigation.logout(scene);
        } catch (IOException exception) {
            LOGGER.log(Level.SEVERE, "Could not reopen sign-in", exception);
        }
    }

    private ClientsController clientsController;
    private EmployeesController employeesController;
    private EventsController eventsController;
    private CalendarController calendarController;

    private void navigate(Button button) {
        String section = button.getText();
        Parent page = pages.get(section);
        if (page == null) {
            try {
                String resource = VIEWS.get(section);
                page = resource == null ? unavailablePage(section) : loadPage(section, resource);
                pages.put(section, page);
            } catch (IOException exception) {
                LOGGER.log(Level.SEVERE, "Could not open " + section, exception);
                page = unavailablePage(section);
            }
        }
        if (activeButton != null) {
            activeButton.pseudoClassStateChanged(ACTIVE, false);
            activeButton.setAccessibleHelp(null);
        }
        activeButton = button;
        activeButton.pseudoClassStateChanged(ACTIVE, true);
        activeButton.setAccessibleHelp("Current section");
        content.setContent(page);
        if (section.equals("Dashboard")) dashboardController.reload(navigation, scene,
                () -> activeButton != null && "Dashboard".equals(activeButton.getText()));
        if (section.equals("Finance") && financeController != null) financeController.reload();
        if (section.equals("Clients") && clientsController != null) clientsController.reload();
        if (section.equals("Employees") && employeesController != null) employeesController.reload();
        if (section.equals("Events") && eventsController != null) eventsController.reload(null);
        if (section.equals("Calendar") && calendarController != null) calendarController.reload();
        content.setHvalue(0);
        content.setVvalue(0);
    }

    private Parent loadPage(String section, String resource) throws IOException {
        FXMLLoader loader = new FXMLLoader(Navigation.resource("manager/" + resource));
        Parent page = loader.load();
        if (section.equals("Calendar")) {
            calendarController = loader.getController();
            calendarController.configure(navigation);
        } else if (section.equals("Employees")) {
            employeesController = loader.getController();
            employeesController.configure(navigation);
        } else if (section.equals("Events")) {
            eventsController = loader.getController();
            eventsController.configure(navigation, null);
        } else if (section.equals("Clients")) {
            clientsController = loader.getController();
            clientsController.configure(navigation);
        } else if (section.equals("Finance")) {
            financeController = loader.getController();
            financeController.configure(navigation, scene,
                    () -> activeButton != null && "Finance".equals(activeButton.getText()));
        } else if (section.equals("Reports")) {
            ReportsController controller = loader.getController();
            controller.configure(navigation);
        } else if (section.equals("My Profile")) {
            ManagerProfileController controller = loader.getController();
            controller.configure(navigation, () -> dashboardController.showManager(navigation.currentUser()));
        }
        return page;
    }

    private static Parent unavailablePage(String section) {
        Label title = new Label(section);
        title.getStyleClass().add("manager-page-title");
        title.relocate(25, 16);
        Label message = new Label("This section is unavailable.");
        message.getStyleClass().add("manager-page-message");
        message.relocate(25, 58);
        return new AnchorPane(title, message);
    }
}
