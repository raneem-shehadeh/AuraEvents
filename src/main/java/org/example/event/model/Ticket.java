package org.example.event.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record Ticket(int ticketId, String barcode, Integer eventKey, Integer seller, String buyer, String phone, String type,
              BigDecimal price, String payment, LocalDateTime soldAt, LocalDateTime checkedAt) {
    public Ticket(String barcode, Integer eventKey, Integer seller, String buyer, String phone,
                  String type, BigDecimal price, String payment, LocalDateTime soldAt, LocalDateTime checkedAt) {
        this(org.example.event.util.DemoIds.next(), barcode, eventKey, seller, buyer, phone,
                type, price, payment, soldAt, checkedAt);
    }

    public boolean isAttended() { return checkedAt != null; }

    public Ticket checkIn(LocalDateTime time) {
        if (isAttended() || time.isBefore(soldAt)) throw new IllegalArgumentException("Invalid check-in time.");
        return new Ticket(ticketId, barcode, eventKey, seller, buyer, phone, type, price, payment, soldAt, time);
    }
}
