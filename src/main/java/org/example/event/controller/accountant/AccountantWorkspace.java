package org.example.event.controller.accountant;

import javafx.css.PseudoClass;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.BorderPane;
import org.example.event.controller.manager.ManagerProfileController;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.model.Role;
import org.example.event.model.User;
import org.example.event.util.Navigation;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

public final class AccountantWorkspace {
    private static final PseudoClass ACTIVE = PseudoClass.getPseudoClass("active");
    private static final String PATH = "accountant/";
    private final Scene scene;
    private final User user;
    private final Navigation navigation;
    private final Map<String, Button> buttons = new LinkedHashMap<>();
    private final ScrollPane content = new ScrollPane();
    private BorderPane shell;
    private Node dashboard;
    private AccountantViews dashboardView;
    private Integer vendorEvent;
    private record CachedView(Node page, AccountantViews view) {}
    private final java.util.Map<String, CachedView> views = new java.util.HashMap<>();
    private Node profilePage;
    private AccountantViews activeFinance;

    public AccountantWorkspace(Scene scene, User user, Navigation navigation) {
        this.scene = scene;
        this.user = user;
        this.navigation = navigation;
    }

    public void show() throws IOException {
        requireAccountant();
        FXMLLoader loader = new FXMLLoader(Navigation.resource(PATH + "AccountantDashboard.fxml"));
        shell = loader.load();
        dashboard = shell.getCenter();
        dashboardView = new AccountantViews(loader);
        dashboardView.connect(navigation, scene, () -> content.getContent() == dashboard);
        for (String route : new String[]{"dashboard", "budgets", "payments", "costs", "revenue", "profit", "profile"}) {
            Button button = dashboardView.get(route + "Nav");
            button.setOnAction(action -> open(route));
            buttons.put(route, button);
        }
        dashboardView.<Button>get("logoutNav").setOnAction(action -> {
            try {
                navigation.logout(scene);
            } catch (IOException failure) {
                ManagementDialogs.blocked(scene.getWindow(), "Log Out", "The sign-in screen could not be opened.");
            }
        });
        content.getStyleClass().add("manager-content");
        content.setFitToWidth(true);
        content.setFitToHeight(true);
        shell.getStylesheets().add(Navigation.resource("css/aura-events.css").toExternalForm());
        showPage("dashboard");
        scene.setRoot(shell);
    }

    private void requireAccountant() {
        if (navigation.currentUser() == null || navigation.currentUser().role() != Role.ACCOUNTANT) {
            throw new IllegalArgumentException("An active Accountant account is required.");
        }
    }

    private void open(String route) {
        var pending = navigation.pendingPayment(user.employeeKey());
        if (pending != null && !pending.uncertain()) return;
        try {
            showPage(route);
        } catch (IOException | RuntimeException failure) {
            java.util.logging.Logger.getLogger(getClass().getName()).log(java.util.logging.Level.WARNING, route, failure);
            ManagementDialogs.blocked(scene.getWindow(), "Accountant Workspace", "This page could not be opened.");
        }
    }

    private void showPage(String route) throws IOException {
        requireAccountant();
        Node page;
        activeFinance = null;
        if (route.equals("dashboard")) {
            page = dashboard;
        } else if (route.equals("profile")) {
            if (profilePage == null) {
                FXMLLoader loader = new FXMLLoader(Navigation.resource("manager/MyProfile.fxml"));
                profilePage = (Parent) loader.load();
                loader.<ManagerProfileController>getController().configure(navigation, () -> {});
            }
            page = profilePage;
        } else {
            CachedView cached = views.get(route);
            if (cached == null) {
                String file = switch (route) {
                    case "budgets" -> "EventBudgets";
                    case "payments" -> "ClientPayments";
                    case "costs", "speakers" -> "VendorCostsSpeakers";
                    case "djs" -> "VendorCostsDJs";
                    case "catering" -> "VendorCostsCatering";
                    case "revenue" -> "TicketRevenue";
                    case "profit" -> "ProfitSummary";
                    default -> throw new IllegalArgumentException("Unknown Accountant page");
                };
                FXMLLoader loader = new FXMLLoader(Navigation.resource(PATH + file + ".fxml"));
                BorderPane layout = loader.load();
                Node center = layout.getCenter();
                layout.setCenter(null);
                var view = new AccountantViews(loader);
                view.connect(navigation, scene, () -> activeFinance == view);
                cached = new CachedView(center, view);
                views.put(route, cached);
            }
            page = cached.page();
            AccountantViews view = cached.view();
            activeFinance = view;
            switch (route) {
                case "budgets" -> view.budgets();
                case "payments" -> view.payments();
                case "revenue" -> view.ticketRevenue();
                case "profit" -> view.profit();
                default -> view.vendorCosts(route, vendorEvent, key -> vendorEvent = key, this::open);
            }
        }
        if (shell.getCenter() != content) shell.setCenter(content);
        content.setContent(page);
        if (route.equals("dashboard")) dashboardView.dashboard();
        content.setVvalue(0);
        content.setHvalue(0);
        String active = switch (route) {
            case "speakers", "djs", "catering" -> "costs";
            default -> route;
        };
        buttons.forEach((key, button) -> {
            button.pseudoClassStateChanged(ACTIVE, key.equals(active));
            button.setAccessibleHelp(key.equals(active) ? "Current section" : null);
        });
    }
}

