package org.example.event.controller.manager;

import org.example.event.model.Client;
import org.example.event.model.Employee;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.controller.shared.StatusBadgeCell;

import javafx.beans.property.ReadOnlyObjectWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ListChangeListener;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.collections.transformation.SortedList;
import javafx.event.ActionEvent;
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

    private ObservableList<Employee> employees;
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
            private final MenuItem delete = new MenuItem("Delete");
            private final MenuButton menu = new MenuButton("Actions", null, details, edit, delete);

            {
                menu.getStyleClass().add("client-actions");
                details.setOnAction(event -> showDetails(getItem()));
                edit.setOnAction(event -> showEditor(getItem()));
                delete.setOnAction(event -> confirmDelete(getItem()));
            }

            @Override
            protected void updateItem(Employee employee, boolean empty) {
                super.updateItem(employee, empty);
                setGraphic(empty || employee == null ? null : menu);
                if (!empty && employee != null) {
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
        Label placeholder = new Label("No matching employees found.");
        placeholder.getStyleClass().add("management-empty");
        table.setPlaceholder(placeholder);
        roleFilter.getItems().setAll(ALL_ROLES);
        roleFilter.getItems().addAll(Employee.ROLES);
        roleFilter.setValue(ALL_ROLES);
        search.textProperty().addListener((observable, before, after) -> filter());
        roleFilter.valueProperty().addListener((observable, before, after) -> filter());
    }

    public void setEmployees(ObservableList<Employee> employees) {
        this.employees = employees;
        matches = new FilteredList<>(employees);
        SortedList<Employee> sorted = new SortedList<>(matches);
        sorted.comparatorProperty().bind(table.comparatorProperty());
        table.setItems(sorted);
        employees.addListener((ListChangeListener<Employee>) change -> updateCounts());
        filter();
        updateCounts();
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
        matches.setPredicate(employee -> (selectedRole == null || selectedRole.equals(ALL_ROLES)
                || selectedRole.equals(employee.role())) && List.of(employee.fullName(), employee.id(), employee.email(),
                employee.phone(), employee.role(), employee.status()).stream()
                .anyMatch(value -> value.toLowerCase(Locale.ROOT).contains(query)));
        table.scrollTo(0);
    }

    private void updateCounts() {
        int year = LocalDate.now().getYear();
        totalCount.setText(Integer.toString(employees.size()));
        organizerCount.setText(Long.toString(employees.stream().filter(e -> e.role().equals(Employee.ORGANIZER)).count()));
        accountantCount.setText(Long.toString(employees.stream().filter(e -> e.role().equals(Employee.ACCOUNTANT)).count()));
        newCount.setText(Long.toString(employees.stream().filter(e -> e.hireDate().getYear() == year).count()));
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
        TextField employeeId = new TextField(existing == null ? "" : existing.id());
        TextField givenName = new TextField(existing == null ? "" : existing.firstName());
        TextField familyName = new TextField(existing == null ? "" : existing.lastName());
        TextField address = new TextField(existing == null ? "" : existing.email());
        TextField telephone = new TextField(existing == null ? "" : existing.phone());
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
        form.add(error, 0, 8, 2, 1);
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().lookupButton(save).addEventFilter(ActionEvent.ACTION, event -> {
            String message = validate(existing, employeeId.getText().strip(), givenName.getText().strip(),
                    familyName.getText().strip(), address.getText().strip(), telephone.getText().strip(),
                    position.getValue(), date.getValue(), accountStatus.getValue());
            if (!message.isEmpty()) {
                error.setText(message);
                event.consume();
            }
        });
        dialog.setResultConverter(button -> button == save
                ? new Employee(employeeId.getText().strip(), givenName.getText().strip(), familyName.getText().strip(),
                        address.getText().strip(), telephone.getText().strip(), position.getValue(), date.getValue(),
                        accountStatus.getValue(), existing == null ? java.util.UUID.randomUUID() : existing.key())
                : null);
        dialog.showAndWait().ifPresent(employee -> {
            if (existing == null) {
                employees.add(employee);
            } else {
                employees.set(employees.indexOf(existing), employee);
            }
            int index = table.getItems().indexOf(employee);
            if (index >= 0) {
                table.getSelectionModel().select(index);
                table.scrollTo(index);
            }
        });
    }

    private String validate(Employee existing, String employeeId, String givenName, String familyName,
                            String address, String telephone, String position, LocalDate date, String accountStatus) {
        if (!employeeId.matches("[A-Za-z0-9][A-Za-z0-9-]{0,19}")) {
            return "Enter an ID of up to 20 letters, digits, or hyphens.";
        }
        if (employees.stream().anyMatch(e -> e != existing && e.id().equalsIgnoreCase(employeeId))) {
            return "That employee ID is already in use.";
        }
        if (givenName.isBlank() || familyName.isBlank()) {
            return "Enter the employee’s first and last names.";
        }
        if (!address.matches("[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+")) {
            return "Enter a valid email address.";
        }
        if (!telephone.matches("\\+?[0-9(). -]+") || !telephone.replaceAll("[^0-9]", "").matches("[0-9]{7,15}")) {
            return "Enter a phone number with 7 to 15 digits.";
        }
        if (position == null || date == null || date.isAfter(LocalDate.now()) || accountStatus == null) {
            return "Choose a role, a hire date no later than today, and a status.";
        }
        return "";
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
        ButtonType delete = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        Dialog<ButtonType> dialog = ManagementDialogs.open(table.getScene().getWindow(), "Delete Employee", delete, ButtonType.CANCEL);
        Label message = new Label("Are you sure you want to delete " + employee.fullName() + "?");
        message.setWrapText(true);
        message.getStyleClass().add("client-delete-message");
        dialog.getDialogPane().setContent(message);
        ((Button) dialog.getDialogPane().lookupButton(delete)).setDefaultButton(false);
        ((Button) dialog.getDialogPane().lookupButton(ButtonType.CANCEL)).setDefaultButton(true);
        dialog.showAndWait().filter(delete::equals).ifPresent(button -> employees.remove(employee));
    }
}
