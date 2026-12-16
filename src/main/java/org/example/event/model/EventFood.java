package org.example.event.model;

import org.example.event.util.SchemaValidation;

import java.math.BigDecimal;
import java.time.LocalTime;

public record EventFood(Integer eventKey, int foodId, LocalTime servingTime, int servingsCount, BigDecimal agreedUnitCost, String specialNotes) {
    public EventFood {
        if (eventKey == null || foodId < 1 || servingTime == null) throw new IllegalArgumentException("Select an event, food menu, and serving time.");
        if (servingsCount < 1) throw new IllegalArgumentException("Servings must be positive.");
        SchemaValidation.money(agreedUnitCost);
        specialNotes = SchemaValidation.optional(specialNotes, "Special notes", 255);
    }

    public BigDecimal totalCost() { return agreedUnitCost.multiply(BigDecimal.valueOf(servingsCount)); }
}
