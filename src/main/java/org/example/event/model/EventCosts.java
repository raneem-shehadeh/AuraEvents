package org.example.event.model;

import java.math.BigDecimal;

public record EventCosts(BigDecimal clientPaid, BigDecimal venue, BigDecimal speaker, BigDecimal dj, BigDecimal food) {
    public static final EventCosts ZERO = new EventCosts(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
            BigDecimal.ZERO, BigDecimal.ZERO);

    public BigDecimal expenses() {
        return venue.add(speaker).add(dj).add(food);
    }
}
