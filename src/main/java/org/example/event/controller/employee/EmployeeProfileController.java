package org.example.event.controller.employee;

import org.example.event.model.Employee;
import org.example.event.controller.shared.EventDialogs;

import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;

import org.example.event.controller.employee.EmployeeWorkspace.View;

public final class EmployeeProfileController {
    private EmployeeWorkspace workspace;

    Runnable configure(EmployeeWorkspace workspace, View view) {
        this.workspace = workspace;
        return configure(view);
    }

    private Runnable configure(View view) {
        TextField first = view.get("firstNameField"), last = view.get("lastNameField"), email = view.get("emailField"),
                phone = view.get("phoneField"), id = view.get("usernameField"), status = view.get("addressField");
        ComboBox<String> hireDate = view.get("departmentComboBox"), role = view.get("roleComboBox");
        id.setEditable(false);
        status.setEditable(false);
        hireDate.setDisable(true);
        role.setDisable(true);
        view.button("saveChanges").setOnAction(action -> {
            view.feedback("profileFeedback", false);
            Employee current = workspace.data.employeeAccount();
            String address = email.getText().strip(), number = phone.getText().strip();
            if (first.getText().isBlank() || last.getText().isBlank()
                    || !address.matches("[^\\s@]+@[^\\s@.]+(?:\\.[^\\s@.]+)+") || !workspace.validPhone(number)) {
                view.text("profileFeedback", "Enter your name, a valid email address, and a valid phone number.");
                return;
            }
            workspace.data.employees.set(workspace.data.employees.indexOf(current), new Employee(current.id(), first.getText().strip(),
                    last.getText().strip(), address, number, current.role(), current.hireDate(), current.status(), current.key()));
            view.text("profileFeedback", "Profile saved.");
            view.feedback("profileFeedback", true);
        });
        return () -> {
            Employee current = workspace.data.employeeAccount();
            first.setText(current.firstName());
            last.setText(current.lastName());
            email.setText(current.email());
            phone.setText(current.phone());
            id.setText(current.id());
            role.setValue("Employee · " + current.role());
            hireDate.setValue(EventDialogs.DATE.format(current.hireDate()));
            status.setText(current.status());
            view.text("profileFeedback", "");
        };
    }

}
