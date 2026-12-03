package org.example.event.model;

import org.example.event.util.SchemaValidation;

import java.math.BigDecimal;

public record DJ(int djId, String fullName, String stageName, String phone, String musicGenre, BigDecimal hourlyRate) {
    public DJ {
        fullName = SchemaValidation.required(fullName, "a DJ name");
        stageName = SchemaValidation.required(stageName, "a stage name");
        phone = SchemaValidation.required(phone, "a phone number");
        musicGenre = SchemaValidation.required(musicGenre, "a music genre");
        SchemaValidation.money(hourlyRate);
    }

    @Override public String toString() { return fullName; }
}
