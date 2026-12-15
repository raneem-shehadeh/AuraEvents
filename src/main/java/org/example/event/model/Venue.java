package org.example.event.model;

import java.math.BigDecimal;

public record Venue(int venueId, String name, String city, String address, int capacity, BigDecimal rentalCost) {
    public Venue {
        name = org.example.event.util.SchemaValidation.required(name, "Venue name");
        city = org.example.event.util.SchemaValidation.required(city, "City");
        address = org.example.event.util.SchemaValidation.address(address);
        org.example.event.util.SchemaValidation.money(rentalCost);
        if (capacity < 1) throw new IllegalArgumentException("Enter a positive capacity.");
    }

    @Override public String toString() { return name; }
}
