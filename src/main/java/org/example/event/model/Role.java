package org.example.event.model;

public enum Role {
    MANAGER, EMPLOYEE, ORGANIZER, ACCOUNTANT;

    @Override public String toString() {
        return name().charAt(0) + name().substring(1).toLowerCase(java.util.Locale.ROOT);
    }
}
