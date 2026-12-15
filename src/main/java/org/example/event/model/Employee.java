package org.example.event.model;

import java.time.LocalDate;
import java.util.List;

public record Employee(Integer key, String firstName, String lastName, String email, String phone,
                       Role accountRole, LocalDate hireDate, boolean isActive, String passwordHash) {
    public Employee {
        firstName = org.example.event.util.SchemaValidation.required(firstName, "First name");
        lastName = org.example.event.util.SchemaValidation.required(lastName, "Last name");
        email = org.example.event.util.SchemaValidation.email(email);
        phone = org.example.event.util.SchemaValidation.phone(phone);
    }

    public static final String ORGANIZER = "Organizer";
    public static final String ACCOUNTANT = "Accountant";
    public static final String ACTIVE = "Active";
    public static final String INACTIVE = "Inactive";
    public static final List<String> ROLES = List.of(ORGANIZER, ACCOUNTANT, "Employee");
    public static final List<String> STATUSES = List.of(ACTIVE, INACTIVE);

    public String id() { return key.toString(); }
    public String status() { return isActive ? ACTIVE : INACTIVE; }
    public String role() { return accountRole.toString(); }
    public String fullName() { return firstName + " " + lastName; }

    public Employee withProfile(String first, String last, String email, String phone) {
        return new Employee(key, first, last, email, phone, accountRole, hireDate, isActive, passwordHash);
    }

    public Employee withActive(boolean active) {
        return new Employee(key, firstName, lastName, email, phone, accountRole, hireDate, active, passwordHash);
    }
}
