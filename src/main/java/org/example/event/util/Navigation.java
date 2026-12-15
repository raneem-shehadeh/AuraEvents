package org.example.event.util;

import javafx.fxml.FXMLLoader;
import javafx.concurrent.Task;
import org.example.event.dao.UserDAO;
import org.example.event.model.Employee;
import org.example.event.model.Ticket;
import org.example.event.controller.accountant.AccountantWorkspace;
import javafx.scene.Parent;
import javafx.scene.Scene;
import org.example.event.controller.employee.EmployeeWorkspace;
import org.example.event.controller.manager.ManagerWorkspace;
import org.example.event.controller.organizer.OrganizerWorkspace;
import org.example.event.controller.shared.LoginController;
import org.example.event.model.User;

import java.io.IOException;
import java.net.URL;
import java.util.Objects;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

public final class Navigation {
    private final Session session = new Session();
    private final UserDAO users = new UserDAO();
    private final java.util.Map<Integer, Ticket> pendingSales = new java.util.concurrent.ConcurrentHashMap<>();
    private boolean profileSavePending;

    public static URL resource(String path) {
        return Objects.requireNonNull(Navigation.class.getResource("/org/example/event/view/" + path), path);
    }

    public Parent loadLogin() throws IOException {
        return loadLogin("");
    }

    private Parent loadLogin(String message) throws IOException {
        FXMLLoader loader = new FXMLLoader(resource("shared/Login3.fxml"));
        Parent login = loader.load();
        LoginController controller = loader.getController();
        controller.setNavigation(this);
        controller.showMessage(message);
        return login;
    }

    public void signIn(Scene scene, String id, String password, Consumer<String> completed) {
        runDatabase(() -> Authentication.authenticate(id, password, users), profile -> {
            if (profile == null) {
                completed.accept("Invalid ID or password.");
                return;
            }
            try {
                showWorkspace(scene, profile);
                completed.accept("");
            } catch (IOException | RuntimeException failure) {
                completed.accept("Could not open the dashboard.");
            }
        }, failure -> completed.accept("Could not verify your login. Check the database connection and try again."));
    }

    private void showWorkspace(Scene scene, Employee profile) throws IOException {
        session.signIn(profile);
        User user = session.user();
        try {
            switch (user.role()) {
                case MANAGER -> new ManagerWorkspace(scene, session.user(), this).show();
                case EMPLOYEE -> new EmployeeWorkspace(scene, this).show();
                case ORGANIZER -> new OrganizerWorkspace(scene, this).show();
                case ACCOUNTANT -> new AccountantWorkspace(scene, session.user(), this).show();
            }
        } catch (IOException | RuntimeException exception) {
            session.clear();
            throw exception;
        }
    }

    public Employee profile() {
        return session.profile();
    }

    public record PendingPayment(org.example.event.model.FinanceSnapshot.Preview preview,
                                 java.math.BigDecimal amount, boolean uncertain) {}

    private final java.util.concurrent.ConcurrentMap<Integer, PendingPayment> pendingPayments =
            new java.util.concurrent.ConcurrentHashMap<>();

    public PendingPayment pendingPayment(int actorId) { return pendingPayments.get(actorId); }

    public boolean startPayment(int actorId, PendingPayment attempt) {
        return pendingPayments.putIfAbsent(actorId, attempt) == null;
    }

    public void markPaymentUncertain(int actorId, PendingPayment attempt) {
        pendingPayments.replace(actorId, attempt, new PendingPayment(attempt.preview(), attempt.amount(), true));
    }

    public void clearPayment(int actorId, PendingPayment attempt) { pendingPayments.remove(actorId, attempt); }

    public User currentUser() {
        return session.user();
    }

    public Ticket pendingSale(int seller) {
        return pendingSales.get(seller);
    }

    public void rememberPendingSale(Ticket attempted) {
        pendingSales.put(attempted.seller(), attempted);
    }

    public void resolvePendingSale(Ticket attempted) {
        pendingSales.remove(attempted.seller(), attempted);
    }

    public <T> void manage(Scene scene, Callable<T> action, Consumer<T> success, Consumer<String> failure) {
        User actor = session.user();
        runDatabase(action, value -> {
            if (session.user() == actor) success.accept(value);
        }, error -> {
            if (session.user() != actor) return;
            if (error instanceof UserDAO.SessionExpired) {
                session.clear();
                failure.accept(error.getMessage());
                try {
                    scene.setRoot(loadLogin(error.getMessage()));
                } catch (IOException unavailable) {
                    session.clear();
                }
            } else {
                failure.accept(error instanceof IllegalArgumentException ? error.getMessage()
                        : "Could not complete the operation. Check the database connection and try again.");
            }
        });
    }

    public void saveProfile(String first, String last, String email, String phone, Consumer<String> completed) {
        User actor = session.user();
        if (actor == null || profileSavePending) {
            completed.accept(actor == null ? "Sign in before editing your profile." : "A profile save is already in progress.");
            return;
        }
        profileSavePending = true;
        runDatabase(() -> users.saveOwnProfile(actor, first, last, email, phone), updated -> {
            profileSavePending = false;
            if (session.user() != actor) return;
            session.signIn(updated);
            completed.accept("");
        }, failure -> {
            profileSavePending = false;
            if (session.user() != actor) return;
            completed.accept(failure instanceof IllegalArgumentException ? failure.getMessage()
                    : "Could not save your profile. Check the database connection and try again.");
        });
    }

    private static <T> void runDatabase(Callable<T> action, Consumer<T> success, Consumer<Throwable> failure) {
        Task<T> task = new Task<>() {
            @Override protected T call() throws Exception { return action.call(); }
        };
        task.setOnSucceeded(event -> success.accept(task.getValue()));
        task.setOnFailed(event -> failure.accept(task.getException()));
        Thread worker = new Thread(task, "aura-database");
        worker.setDaemon(true);
        worker.start();
    }

    public void logout(Scene scene) throws IOException {
        Parent login = loadLogin();
        session.clear();
        scene.setRoot(login);
    }
}
