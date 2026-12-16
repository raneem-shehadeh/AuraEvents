package org.example.event.controller.manager;

import org.example.event.model.Role;
import org.example.event.util.Navigation;
import org.example.event.dao.UserDAO;
import javafx.scene.control.PasswordField;
import org.example.event.model.Employee;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.controller.shared.StatusBadgeCell;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.fxml.FXML;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.MenuButton;
import javafx.scene.control.MenuItem;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Region;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

public class EmployeesController {
    private static final String ALL_ROLES = "All Roles";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH);

    @FXML private TextField search;
    @FXML private ComboBox<String> roleFilter;
    @FXML private TableView<Employee> table;
    @FXML private TableColumn<Employee, String> id, firstName, lastName, email, phone, role, status;
    @FXML private TableColumn<Employee, LocalDate> hireDate;
    @FXML private TableColumn<Employee, Employee> actions;
    @FXML private Label totalCount, organizerCount, accountantCount, newCount;

    private final ObservableList<Employee> employees = FXCollections.observableArrayList();
    private final UserDAO dao = new UserDAO();
    private final Label placeholder = new Label();
    private Navigation navigation;
    private int loadRequest;
    private FilteredList<Employee> matches;

    @FXML
    private void initialize() {
        bind(id, Employee::id);
        bind(firstName, Employee::firstName);
        bind(lastName, Employee::lastName);
        bind(email, Employee::email);
        bind(phone, Employee::phone);
        bind(role, Employee::role);
        bind(hireDate, Employee::hireDate);
        bind(status, Employee::status);
        bind(actions, Function.identity());
        for (var column : List.of(id, firstName, lastName, email, phone, role)) {
            column.setCellFactory(ignored -> textCell(Function.identity()));
        }
        hireDate.setCellFactory(ignored -> textCell(DATE::format));
        status.setCellFactory(ignored -> new StatusBadgeCell<>());
        actions.setSortable(false);
        actions.setCellFactory(ignored -> new TableCell<>() {
            private final MenuItem details = new MenuItem("View Details");
            private final MenuItem edit = new MenuItem("Edit");
            private final MenuItem delete = new MenuItem("Deactivate");
            private final MenuItem permanentDelete = new MenuItem("Delete");
            private final MenuButton menu = new MenuButton("Actions", null, details, edit, delete, permanentDelete);

            {
                menu.getStyleClass().add("client-actions");
                details.setOnAction(event -> showDetails(getItem()));
                edit.setOnAction(event -> showEditor(getItem()));
                delete.setOnAction(event -> confirmDelete(getItem()));
                permanentDelete.setOnAction(event -> confirmPermanentDelete(getItem()));
            }

            @Override
            protected void updateItem(Employee employee, boolean empty) {
                super.updateItem(employee, empty);
                setGraphic(empty || employee == null ? null : menu);
                if (!empty && employee != null) {
                    delete.setText(Employee.ACTIVE.equals(employee.status()) ? "Deactivate" : "Reactivate");
                    menu.setAccessibleText("Actions for " + employee.fullName());
                }
            }
        });

        table.setColumnResizePolicy(TableView.UNCONSTRAINED_RESIZE_POLICY);
        table.widthProperty().addListener((observable, previous, width) -> {
            double minimum = table.getColumns().stream().mapToDouble(TableColumn::getMinWidth).sum();
            double extra = Math.max(0, width.doubleValue() - minimum - 20);
            firstName.setPrefWidth(firstName.getMinWidth() + extra * 0.25);
            lastName.setPrefWidth(lastName.getMinWidth() + extra * 0.25);
            email.setPrefWidth(email.getMinWidth() + extra * 0.5);
        });
        placeholder.setText("No matching employees found.");
        placeholder.getStyleClass().add("management-empty");
        table.setPlaceholder(placeholder);
        roleFilter.getItems().setAll(ALL_ROLES);
        roleFilter.getItems().addAll(Employee.ROLES);
        roleFilter.setValue(ALL_ROLES);
        search.textProperty().addListener((observable, before, after) -> filter());
        roleFilter.valueProperty().addListener((observable, before, after) -> filter());
    }

    public void configure(Navigation navigation) {
        this.navigation = navigation;
        matches = new FilteredList<>(employees);
        SortedList<Employee> sorted = new SortedList<>(matches);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        employees.addListener((ListChangeListener<Employee>) change -> updateCounts());
        filter();
        updateCounts();
    }

    public void reload() {
        reload(null);
    }

    private void reload(Integer selectId) {
        int request = ++loadRequest;
        var actor = navigation.currentUser();
        placeholder.setText("Loading employees…");
        navigation.manage(table.getScene(), () -> dao.listStaff(actor), rows -> {
            if (request != loadRequest) return;
            placeholder.setText("No matching employees found.");
            employees.setAll(rows);
            if (selectId != null) {
                table.getItems().stream().filter(employee -> selectId.equals(employee.key())).findFirst().ifPresent(employee -> {
                    table.getSelectionModel().select(employee);
                    table.scrollTo(employee);
                });
            }
        }, error -> {
            if (request != loadRequest) return;
            placeholder.setText(error);
            employees.clear();
        });
    }

    private static <T> void bind(TableColumn<Employee, T> column, Function<Employee, T> getter) {
        column.setCellValueFactory(cell -> new ReadOnlyObjectWrapper<>(getter.apply(cell.getValue())));
    }

    private static <T> TableCell<Employee, T> textCell(Function<T, String> formatter) {
        return new TableCell<>() {
            @Override
            protected void updateItem(T item, boolean empty) {
                super.updateItem(item, empty);
                String text = empty || item == null ? null : formatter.apply(item);
                setText(text);
                setTooltip(text == null ? null : new Tooltip(text));
            }
        };
    }

    private void filter() {
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        String selectedRole = roleFilter.getValue();
        matches.setPredicate(employee -> employee.accountRole() != Role.MANAGER && (selectedRole == null || selectedRole.equals(ALL_ROLES)
                || selectedRole.equals(employee.role())) && List.of(employee.fullName(), employee.id(), employee.email(),
                employee.phone(), employee.role(), employee.status()).stream()
                .anyMatch(value -> value.toLowerCase(Locale.ROOT).contains(query)));
        table.scrollTo(0);
    }

    private void updateCounts() {
        int year = LocalDate.now().getYear();
        totalCount.setText(Long.toString(employees.stream().filter(user -> user.accountRole() != Role.MANAGER).count()));
        organizerCount.setText(Long.toString(employees.stream().filter(e -> e.role().equals(Employee.ORGANIZER)).count()));
        accountantCount.setText(Long.toString(employees.stream().filter(e -> e.role().equals(Employee.ACCOUNTANT)).count()));
        newCount.setText(Long.toString(employees.stream().filter(e -> e.accountRole() != Role.MANAGER && e.hireDate().getYear() == year).count()));
    }

    @FXML private void clearFilters() {
        search.clear();
        roleFilter.setValue(ALL_ROLES);
    }

    @FXML private void addEmployee() {
        showEditor(null);
    }

    private void showEditor(Employee existing) {
        ButtonType save = new ButtonType("Save", ButtonBar.ButtonData.OK_DONE);
        Dialog<Employee> dialog = ManagementDialogs.open(table.getScene().getWindow(),
                existing == null ? "Add Employee" : "Edit Employee", save, ButtonType.CANCEL);
        TextField employeeId = new TextField(existing == null ? "Generated on save" : existing.id());
        employeeId.setEditable(false);
        PasswordField password = new PasswordField();
        TextField visiblePassword = new TextField();
        visiblePassword.textProperty().bindBidirectional(password.textProperty());
        visiblePassword.setVisible(false);
        visiblePassword.setManaged(false);
        password.managedProperty().bind(password.visibleProperty());
        visiblePassword.managedProperty().bind(visiblePassword.visibleProperty());
        javafx.scene.shape.SVGPath eyeIcon = new javafx.scene.shape.SVGPath();
        eyeIcon.setContent("M1 12s4-7 11-7 11 7 11 7-4 7-11 7S1 12 1 12zm11-4a4 4 0 1 0 0 8 4 4 0 0 0 0-8z");
        eyeIcon.getStyleClass().add("password-toggle-icon");
        Button togglePassword = new Button();
        togglePassword.setGraphic(eyeIcon);
        togglePassword.getStyleClass().add("password-toggle-btn");
        togglePassword.setFocusTraversable(false);
        togglePassword.setTooltip(new Tooltip("Show password"));
        togglePassword.setOnAction(e -> {
            boolean show = !visiblePassword.isVisible();
            visiblePassword.setVisible(show);
            password.setVisible(!show);
            togglePassword.setTooltip(new Tooltip(show ? "Hide password" : "Show password"));
        });
        javafx.scene.layout.StackPane passwordStack = new javafx.scene.layout.StackPane(password, visiblePassword);
        javafx.scene.layout.HBox.setHgrow(passwordStack, javafx.scene.layout.Priority.ALWAYS);
        javafx.scene.layout.HBox passwordBox = new javafx.scene.layout.HBox(6, passwordStack, togglePassword);
        passwordBox.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        TextField givenName = new TextField(existing == null ? "" : existing.firstName());
        TextField familyName = new TextField(existing == null ? "" : existing.lastName());
        TextField address = new TextField(existing == null ? "" : existing.email());
        TextField telephone = new TextField(existing == null ? "" : existing.phone());
        org.example.event.util.SchemaValidation.limitText(givenName, 100);
        org.example.event.util.SchemaValidation.limitText(familyName, 100);
        org.example.event.util.SchemaValidation.limitText(address, 100);
        org.example.event.util.SchemaValidation.restrictPhone(telephone);
        ComboBox<String> position = new ComboBox<>(FXCollections.observableArrayList(Employee.ROLES));
        position.setValue(existing == null ? null : existing.role());
        position.setPromptText("Select a role");
        DatePicker date = new DatePicker(existing == null ? LocalDate.now() : existing.hireDate());
        date.setEditable(false);
        ComboBox<String> accountStatus = new ComboBox<>(FXCollections.observableArrayList(Employee.STATUSES));
        accountStatus.setValue(existing == null ? Employee.ACTIVE : existing.status());
        Label error = new Label();
        error.setWrapText(true);
        error.getStyleClass().add("client-form-error");

        GridPane form = ManagementDialogs.fields();
        form.getStyleClass().add("client-edit-form");
        addRows(form, List.of(employeeId, givenName, familyName, address, telephone, position, date, accountStatus));
        if (existing == null) form.addRow(8, new Label("Initial password"), passwordBox);
        form.add(error, 0, 9, 2, 1);
        dialog.getDialogPane().setContent(form);
        ManagementDialogs.saveAsync(dialog, save, error, table.getScene(), navigation, () -> {
            if (position.getValue() == null || date.getValue() == null || accountStatus.getValue() == null) {
                throw new IllegalArgumentException("Choose a role, a hire date no later than today, and a status.");
            }
            var employee = new Employee(existing == null ? null : existing.key(),
                    givenName.getText(), familyName.getText(), address.getText(), telephone.getText(),
                    Role.valueOf(position.getValue().toUpperCase(Locale.ROOT)), date.getValue(),
                    Employee.ACTIVE.equals(accountStatus.getValue()), null);
            var actor = navigation.currentUser();
            String initialPassword = password.getText();
            return () -> existing == null ? dao.createStaff(actor, employee, initialPassword) : dao.updateStaff(actor, employee);
        });
        dialog.showAndWait().ifPresent(employee -> reload(employee.key()));
    }

    private static void addRows(GridPane grid, List<? extends Region> controls) {
        List<String> labels = List.of("ID", "First Name", "Last Name", "Email", "Phone", "Role", "Hire Date", "Status");
        for (int row = 0; row < labels.size(); row++) {
            Region control = controls.get(row);
            Label label = new Label(labels.get(row));
            label.setLabelFor(control);
            if (!control.getStyleClass().contains("event-status-badge")) {
                control.setMaxWidth(Double.MAX_VALUE);
            }
            grid.addRow(row, label, control);
        }
    }

    private void showDetails(Employee employee) {
        Dialog<ButtonType> dialog = ManagementDialogs.open(table.getScene().getWindow(), "Employee Details", ButtonType.CLOSE);
        GridPane details = ManagementDialogs.fields();
        Label badge = new Label();
        StatusBadgeCell.styleBadge(badge, employee.status());
        addRows(details, List.of(ManagementDialogs.value(employee.id()), ManagementDialogs.value(employee.firstName()),
                ManagementDialogs.value(employee.lastName()), ManagementDialogs.value(employee.email()),
                ManagementDialogs.value(employee.phone()), ManagementDialogs.value(employee.role()),
                ManagementDialogs.value(DATE.format(employee.hireDate())), badge));
        dialog.getDialogPane().setContent(details);
        dialog.showAndWait();
    }

    private void confirmDelete(Employee employee) {
        boolean activating = Employee.INACTIVE.equals(employee.status());
        String action = activating ? "Reactivate" : "Deactivate";
        ButtonType apply = new ButtonType(action, ButtonBar.ButtonData.OK_DONE);
        Dialog<Employee> dialog = ManagementDialogs.open(table.getScene().getWindow(), action + " Employee", apply, ButtonType.CANCEL);
        Label message = new Label("Are you sure you want to " + action.toLowerCase(Locale.ROOT) + " " + employee.fullName() + "?");
        message.setWrapText(true);
        message.getStyleClass().add("client-delete-message");
        Label feedback = new Label();
        feedback.setWrapText(true);
        feedback.getStyleClass().add("client-form-error");
        dialog.getDialogPane().setContent(new javafx.scene.layout.VBox(8, message, feedback));
        ((Button) dialog.getDialogPane().lookupButton(apply)).setDefaultButton(false);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        ManagementDialogs.saveAsync(dialog, apply, feedback, table.getScene(), navigation, () -> {
            var actor = navigation.currentUser();
            return () -> dao.setStaffActive(actor, employee, activating);
        });
        dialog.showAndWait().ifPresent(updated -> reload());
    }

    private void confirmPermanentDelete(Employee employee) {
        ButtonType apply = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        Dialog<Employee> dialog = ManagementDialogs.open(table.getScene().getWindow(), "Delete Employee", apply, ButtonType.CANCEL);
        Label message = new Label("Permanently delete " + employee.fullName() + "? This cannot be undone.");
        message.setWrapText(true);
        message.getStyleClass().add("client-delete-message");
        Label feedback = new Label();
        feedback.setWrapText(true);
        feedback.getStyleClass().add("client-form-error");
        dialog.getDialogPane().setContent(new javafx.scene.layout.VBox(8, message, feedback));
        ((Button) dialog.getDialogPane().lookupButton(apply)).setDefaultButton(false);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        ManagementDialogs.saveAsync(dialog, apply, feedback, table.getScene(), navigation, () -> {
            var actor = navigation.currentUser();
            return () -> {
                dao.deleteStaff(actor, employee);
                return employee;
            };
        });
        dialog.showAndWait().ifPresent(removed -> reload());
    }
}
