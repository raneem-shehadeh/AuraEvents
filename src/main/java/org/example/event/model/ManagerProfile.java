package org.example.event.model;

public record ManagerProfile(String firstName, String lastName, String email, String phone,
                             String department, String address) {
    public String fullName() {
        return firstName + " " + lastName;
    }
}
