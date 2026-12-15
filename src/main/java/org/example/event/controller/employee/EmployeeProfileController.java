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
        org.example.event.util.SchemaValidation.limitText(first, 100);
        org.example.event.util.SchemaValidation.limitText(last, 100);
        org.example.event.util.SchemaValidation.limitText(email, 100);
        org.example.event.util.SchemaValidation.restrictPhone(phone);
        id.setEditable(false);
        status.setEditable(false);
        hireDate.setDisable(true);
        role.setDisable(true);
        view.button("saveChanges").setOnAction(action -> {
            workspace.navigationContext.saveProfile(first.getText(), last.getText(), email.getText(),
                    phone.getText(), error -> {
                        view.feedback("profileFeedback", error.isEmpty());
                        view.text("profileFeedback", error.isEmpty() ? "Profile saved." : error);
                    });
        });
        return () -> {
            Employee current = workspace.navigationContext.profile();
            first.setText(current.firstName());
            last.setText(current.lastName());
            email.setText(current.email());
            phone.setText(current.phone());
            id.setText(current.id());
            role.setValue(current.role());
            hireDate.setValue(EventDialogs.DATE.format(current.hireDate()));
            status.setText(current.status());
            view.text("profileFeedback", "");
        };
    }

}
