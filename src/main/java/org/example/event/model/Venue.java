package org.example.event.model;

import java.math.BigDecimal;

public record Venue(int venueId, String name, String city, String address, int capacity, BigDecimal rentalCost) {
    public Venue(String name, String city, String address, int capacity, BigDecimal rentalCost) {
        this(org.example.event.util.DemoIds.next(), name, city, address, capacity, rentalCost);
    }

    @Override public String toString() { return name; }
}
