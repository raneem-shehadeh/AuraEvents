package org.example.event.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

public record Ticket(String barcode, UUID eventKey, String eventName, UUID seller, String buyer, String phone, String type,
              BigDecimal price, String payment, LocalDateTime soldAt, LocalDateTime checkedAt, UUID checkedBy) {
    public Ticket checkIn(UUID employee, LocalDateTime time) {
        return new Ticket(barcode, eventKey, eventName, seller, buyer, phone, type, price, payment, soldAt, time, employee);
    }
}
