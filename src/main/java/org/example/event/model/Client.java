package org.example.event.model;

import java.util.Locale;

public record Client(Integer key, String name, String phone, String email, String address, String contact) {
    public Client {
        name = org.example.event.util.SchemaValidation.required(name, "Client name");
        phone = org.example.event.util.SchemaValidation.phone(phone);
        email = org.example.event.util.SchemaValidation.email(email);
        address = org.example.event.util.SchemaValidation.address(address);
        contact = org.example.event.util.SchemaValidation.required(contact, "Contact person");
    }

    public String id() { return String.format(Locale.ROOT, "C-%03d", key); }
}
