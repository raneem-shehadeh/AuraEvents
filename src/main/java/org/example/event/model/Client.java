package org.example.event.model;

import java.util.Locale;

public record Client(Integer key, String name, String phone, String email, String address, String contact) {
    public String id() { return String.format(Locale.ROOT, "C-%03d", key); }
}
