package org.example.event.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record Ticket(int ticketId, String barcode, Integer eventKey, Integer seller, String buyer, String phone, String type,
              BigDecimal price, String payment, LocalDateTime soldAt, LocalDateTime checkedAt) {
    public Ticket {
        barcode = org.example.event.util.SchemaValidation.barcode(barcode);
        buyer = org.example.event.util.SchemaValidation.required(buyer, "Buyer name");
        phone = org.example.event.util.SchemaValidation.phone(phone);
        org.example.event.util.SchemaValidation.money(price);
        if (ticketId <= 0 || soldAt == null || checkedAt != null && checkedAt.isBefore(soldAt))
            throw new IllegalArgumentException("Invalid ticket identity or timestamp.");
    }

    public boolean isAttended() { return checkedAt != null; }


}
