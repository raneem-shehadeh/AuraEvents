package org.example.event.controller.organizer;

import org.example.event.dao.EventDAO;
import org.example.event.controller.shared.ManagementDialogs;
import javafx.css.PseudoClass;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.AnchorPane;
import javafx.scene.layout.BorderPane;
import org.example.event.controller.manager.ClientsController;
import org.example.event.controller.shared.EventsController;
import org.example.event.model.Event;
import org.example.event.util.Navigation;

import java.io.IOException;

public final class OrganizerWorkspace {
    private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
    private final Scene scene;
    private final Navigation navigation;
    private final ScrollPane content = new ScrollPane();
    private AnchorPane sidebar;
    private Integer selectedEvent;
    private PlanningCategory selectedCategory = PlanningCategory.SPEAKER;
    private PlanningController activePlanning;
    private record CachedPage(Parent page, Object controller) {}
    private final java.util.Map<String, CachedPage> pages = new java.util.HashMap<>();
    private final PlanningPrice planningPrice = new PlanningPrice();

    public OrganizerWorkspace(Scene scene, Navigation navigation) {
        this.scene = scene;
        this.navigation = navigation;
    }

    public void show() throws IOException {
        sidebar = FXMLLoader.load(Navigation.resource("organizer/Sidebar.fxml"));
        sidebar.getStyleClass().add("employee-sidebar");
        for (var child : sidebar.getChildren()) {
            if (child instanceof Button button) {
                button.setOnAction(action -> {
                    if (!approveLeaving()) return;
                    switch (button.getText()) {
                        case "Log Out" -> logout();
                        case "Event Planning" -> planning(selectedCategory, selectedEvent);
                        case "Vendor Directory" -> vendors(PlanningCategory.SPEAKER);
                        default -> open(button.getText());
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
        open("Dashboard");
        scene.setRoot(shell);
    }

    void open(String section) {
        switch (section) {
            case "Dashboard" -> load(section, "OrganizerDashboard", (OrganizerDashboardController controller) -> {})
                    .reload(this, navigation, scene);
            case "Events" -> openEvents(null);
            case "Clients" -> clients(false);
            case "Venues" -> load(section, "Venues", (CatalogController controller) -> controller.configureVenues(navigation)).reload();
            case "My Profile" -> load(section, "MyProfile", (OrganizerProfileController controller) ->
                    controller.configure(navigation, () -> {}));
            default -> throw new IllegalArgumentException("Unknown Organizer section: " + section);
        }
    }

    void clients(boolean add) {
        ClientsController controller = load("Clients", "Clients", (ClientsController page) -> {
            page.restrictToOrganizer();
            page.configure(navigation);
        });
        controller.reload();
        if (add) controller.addClient();
    }

    private void openEvents(Integer selectedId) {
        load("Events", "Events", (EventsController controller) -> controller.configure(navigation, this::createEvent, event -> planning(PlanningCategory.SPEAKER, event.key())))
                .reload(selectedId);
    }

    void createEvent() {
        var dao = new EventDAO();
        var actor = navigation.currentUser();
        var page = content.getContent();
        navigation.manage(scene, () -> dao.formChoices(actor), choices -> {
            if (page != content.getContent()) return;
            PlanningDialogs.create(scene, navigation, dao, choices).ifPresent(event -> planning(PlanningCategory.SPEAKER, event.key()));
        }, error -> {
            if (navigation.currentUser() != null && page == content.getContent()) {
                ManagementDialogs.blocked(scene.getWindow(), "New Planning Event", error);
            }
        });
    }

    void planning(PlanningCategory kind, Integer event) {
        if (!approveLeaving()) return;
        selectedEvent = event;
        selectedCategory = kind;
        String file = switch (kind) {
            case SPEAKER -> "EventPlanningSpeakers";
            case DJ -> "EventPlanningDJs";
            case CATERING -> "EventPlanningCatering";
        };
        load("Event Planning", file, (PlanningController controller) ->
                controller.configure(this, navigation, kind)).load(event);
    }

    PlanningPrice planningPrice() {
        return planningPrice;
    }

    void selectEvent(Event event) {
        selectedEvent = event == null ? null : event.key();
    }

    void vendors(PlanningCategory kind) {
        if (!approveLeaving()) return;
        String file = switch (kind) {
            case SPEAKER -> "VendorsSpeakers";
            case DJ -> "VendorsDJs";
            case CATERING -> "VendorsFoodMenus";
        };
        load("Vendor Directory", file, (CatalogController controller) -> controller.configureVendors(this, navigation, kind)).reload();
    }

    @SuppressWarnings("unchecked")
    private <T> T load(String section, String file, java.util.function.Consumer<T> configure) {
        try {
            CachedPage cached = pages.get(file);
            if (cached == null) {
                var loader = new FXMLLoader(Navigation.resource("organizer/" + file + ".fxml"));
                Parent page = loader.load();
                T controller = loader.getController();
                configure.accept(controller);
                cached = new CachedPage(page, controller);
                pages.put(file, cached);
            }
            Parent page = cached.page();
            T controller = (T) cached.controller();
            activePlanning = controller instanceof PlanningController planning ? planning : null;
            content.setContent(page);
            content.setHvalue(0);
            content.setVvalue(0);
            for (var child : sidebar.getChildren()) {
                if (child instanceof Button button) {
                    boolean current = button.getText().equals(section);
                    button.pseudoClassStateChanged(ACTIVE, current);
                    button.setAccessibleHelp(current ? "Current section" : null);
                }
            }
            return controller;
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException("Could not load Organizer " + section, exception);
        }
    }

    private boolean approveLeaving() { return activePlanning == null || activePlanning.approveLeaving(); }

    private void logout() {
        try {
            navigation.logout(scene);
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }
}
