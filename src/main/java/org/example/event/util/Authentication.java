package org.example.event.util;

import org.example.event.model.Employee;
import org.example.event.model.Role;
import org.example.event.model.User;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class Authentication {
    private static final String DEMO_MANAGER_ID = "1234567890";

    private Authentication() {}

    static User authenticate(String id, String password, ApplicationData data) {
        String managerId = System.getenv("AURA_MANAGER_ID");
        String managerPassword = System.getenv("AURA_MANAGER_PASSWORD");
        if (managerId == null) managerId = DEMO_MANAGER_ID;

        if (id.equals(managerId) && managerPassword != null && !managerPassword.isBlank()
                && passwordsMatch(managerPassword, password)) {
            return new User(id, data.managerProfile().fullName(), Role.MANAGER, null);
        }

        Employee employee = data.employeeAccount();
        String employeePassword = System.getenv("AURA_EMPLOYEE_PASSWORD");
        if (employee != null && employee.id().equals(id) && employee.status().equals(Employee.ACTIVE)
                && employeePassword != null && !employeePassword.isBlank() && passwordsMatch(employeePassword, password)) {
            return new User(employee.id(), employee.fullName(), Role.EMPLOYEE, employee.key());
        }
        return null;
    }

    private static boolean passwordsMatch(String expected, String entered) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), entered.getBytes(StandardCharsets.UTF_8));
    }
}
