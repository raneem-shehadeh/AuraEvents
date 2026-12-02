package org.example.event.model;

import java.time.LocalDate;
import java.util.UUID;

public record Client(String id, String name, String phone, String email, String address, String contact,
              int events, String status, LocalDate joined, UUID key) {
    public Client(String id, String name, String phone, String email, String address, String contact,
           int events, String status, LocalDate joined) {
        this(id, name, phone, email, address, contact, events, status, joined, UUID.randomUUID());
    }
    public static final String ACTIVE = "Active";
    public static final String INACTIVE = "Inactive";
}
