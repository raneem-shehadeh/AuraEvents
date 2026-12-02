package org.example.event.model;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record Employee(String id, String firstName, String lastName, String email, String phone,
                String role, LocalDate hireDate, String status, UUID key) {
    public Employee(String id, String firstName, String lastName, String email, String phone,
             String role, LocalDate hireDate, String status) {
        this(id, firstName, lastName, email, phone, role, hireDate, status, UUID.randomUUID());
    }
    public static final String ORGANIZER = "Organizer";
    public static final String ACCOUNTANT = "Accountant";
    public static final String ACTIVE = "Active";
    public static final String INACTIVE = "Inactive";
    public static final List<String> ROLES = List.of(ORGANIZER, ACCOUNTANT);
    public static final List<String> STATUSES = List.of(ACTIVE, INACTIVE);

    public String fullName() {
        return firstName + " " + lastName;
    }
}
