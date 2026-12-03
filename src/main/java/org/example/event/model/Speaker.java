package org.example.event.model;

import org.example.event.util.SchemaValidation;

public record Speaker(int speakerId, String name, String specialty, String phone, String email, String organization) {
    public Speaker {
        name = SchemaValidation.required(name, "a speaker name");
        specialty = SchemaValidation.required(specialty, "a specialty");
        phone = SchemaValidation.required(phone, "a phone number");
        email = SchemaValidation.required(email, "an email address");
        organization = organization == null ? "" : organization.strip();
    }

    @Override public String toString() { return name; }
}
