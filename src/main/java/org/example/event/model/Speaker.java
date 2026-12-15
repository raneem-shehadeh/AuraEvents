package org.example.event.model;

import org.example.event.util.SchemaValidation;

public record Speaker(int speakerId, String name, String specialty, String phone, String email, String organization) {
    public Speaker {
        name = SchemaValidation.required(name, "a speaker name");
        specialty = SchemaValidation.required(specialty, "a specialty");
        phone = SchemaValidation.phone(phone);
        email = SchemaValidation.email(email);
        organization = SchemaValidation.optional(organization, "Organization", 100);
    }

    @Override public String toString() { return name; }
}
