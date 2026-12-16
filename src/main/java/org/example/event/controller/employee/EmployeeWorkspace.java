package org.example.event.controller.employee;

import org.example.event.util.Navigation;
import org.example.event.util.Money;
import org.example.event.controller.shared.EventsController;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.css.PseudoClass;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.BorderPane;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;


public final class EmployeeWorkspace {
    private static final Logger LOGGER = Logger.getLogger(EmployeeWorkspace.class.getName());
    private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd MMM uuuu HH:mm", Locale.ENGLISH);
    static final DateTimeFormatter HEADER_DATE = DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH);
    static final List<String> TYPES = List.of("Regular", "VIP", "Student");
    private static final Map<String, String> FILES = Map.of("Dashboard", "Dashboard", "Sell Ticket", "SellTicket",
            "Check-In", "CheckIn", "My Sales", "MySales", "Events", "Events", "My Profile", "MyProfile");

    final Scene scene;
    final int employeeKey;
    final Navigation navigationContext;
    private final ScrollPane content = new ScrollPane();
    private final Map<String, View> views = new HashMap<>();
    private final Map<String, Button> navigation = new HashMap<>();
    private Button active;
    private boolean ticketWritePending;

    public EmployeeWorkspace(Scene scene, Navigation navigationContext) {
        this.scene = scene;
        this.employeeKey = navigationContext.currentUser().employeeKey();
        this.navigationContext = navigationContext;
    }

    public void show() throws IOException {
        AnchorPane sidebar = FXMLLoader.load(Navigation.resource("employee/Sidebar.fxml"));
        for (Node child : sidebar.getChildren()) {
            if (child instanceof Button button) {
                String section = button.getText();
                navigation.put(section, button);
                button.setOnAction(action -> {
                    if (ticketWritePending) return;
                    try {
                        if (section.equals("Log Out")) {
                            navigationContext.logout(scene);
                        } else {
                            navigate(section);
                        }
                    } catch (IOException exception) {
                        LOGGER.log(Level.SEVERE, "Could not open " + section, exception);
                    }
                });
            }
        }
        content.getStyleClass().add("manager-content");
        content.setFitToWidth(true);
        content.setFitToHeight(true);
        BorderPane shell = new BorderPane(content);
        shell.setLeft(sidebar);
        shell.getStylesheets().add(Navigation.resource("css/aura-events.css").toExternalForm());
        navigate("Dashboard");
        scene.setRoot(shell);
    }

    void openSection(String section) {
        if (ticketWritePending) return;
        try {
            navigate(section);
        } catch (IOException exception) {
            LOGGER.log(Level.SEVERE, "Could not open " + section, exception);
        }
    }

    void setTicketWritePending(boolean pending) {
        ticketWritePending = pending;
        navigation.values().forEach(button -> button.setDisable(pending));
    }

    private void navigate(String section) throws IOException {
        View view = views.get(section);
        if (view == null) {
            FXMLLoader loader = new FXMLLoader(Navigation.resource("employee/" + FILES.get(section) + ".fxml"));
            view = new View(loader.load(), loader.getNamespace());
            View loaded = view;
            view.refresh = switch (section) {
                case "Dashboard" -> ((EmployeeDashboardController) loader.getController()).configure(this, loaded);
                case "Sell Ticket" -> ((SellTicketController) loader.getController()).configure(this, loaded);
                case "Check-In" -> ((CheckInController) loader.getController()).configure(this, loaded);
                case "My Sales" -> ((MySalesController) loader.getController()).configure(this, loaded);
                case "Events" -> events(loader.getController());
                case "My Profile" -> ((EmployeeProfileController) loader.getController()).configure(this, loaded);
                default -> throw new IllegalArgumentException(section);
            };
            views.put(section, view);
        }
        if (active != null) {
            active.pseudoClassStateChanged(ACTIVE, false);
            active.setAccessibleHelp(null);
        }
        active = navigation.get(section);
        active.pseudoClassStateChanged(ACTIVE, true);
        active.setAccessibleHelp("Current section");
        content.setContent(view.root);
        view.refresh.run();
        content.setHvalue(0);
        content.setVvalue(0);
    }

    boolean showing(View view) { return content.getContent() == view.root; }

    private Runnable events(EventsController controller) {
        controller.configure(navigationContext, null);
        return () -> controller.reload(null);
    }

    static String money(BigDecimal price) {
        return Money.format(price);
    }

    static <T> void columns(TableView<T> table, List<Function<T, String>> getters) {
        for (int index = 0; index < getters.size(); index++) {
            @SuppressWarnings("unchecked")
            TableColumn<T, String> column = (TableColumn<T, String>) table.getColumns().get(index);
            var getter = getters.get(index);
            column.setCellValueFactory(cell -> new ReadOnlyStringWrapper(getter.apply(cell.getValue())));
        }
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
    }

    static final class View {
        final Parent root;
        final Map<String, Object> fields;
        Runnable refresh;

        View(Parent root, Map<String, Object> fields) {
            this.root = root;
            this.fields = fields;
        }

        @SuppressWarnings("unchecked")
        <T> T get(String name) {
            return (T) fields.get(name);
        }

        Button button(String name) {
            return get(name);
        }

        void text(String name, Object value) {
            ((Label) fields.get(name)).setText(String.valueOf(value));
        }

        void feedback(String name, boolean success) {
            Label label = get(name);
            label.getStyleClass().remove("employee-feedback-success");
            if (success) {
                label.getStyleClass().add("employee-feedback-success");
            }
        }
    }
}
