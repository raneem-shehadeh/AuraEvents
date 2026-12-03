package org.example.event.model;

import org.example.event.util.SchemaValidation;

import java.math.BigDecimal;
import java.time.LocalTime;

public record EventDJ(Integer eventKey, int djId, LocalTime performanceStart, LocalTime performanceEnd, BigDecimal agreedCost) {
    public EventDJ {
        if (eventKey == null || djId < 1) throw new IllegalArgumentException("Select an event and DJ.");
        SchemaValidation.timeRange(performanceStart, performanceEnd);
        SchemaValidation.money(agreedCost);
    }

}
