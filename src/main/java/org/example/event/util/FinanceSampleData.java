package org.example.event.util;

import org.example.event.model.Event;
import org.example.event.model.EventCosts;

import java.math.BigDecimal;
import java.math.RoundingMode;

final class FinanceSampleData {
    private FinanceSampleData() {}

    static EventCosts forEvent(Event event, int index) {
        BigDecimal paid = switch (index % 3) {
            case 0 -> event.budget();
            case 1 -> event.budget().divide(BigDecimal.TWO, 2, RoundingMode.HALF_UP);
            default -> BigDecimal.ZERO;
        };
        return new EventCosts(paid, BigDecimal.valueOf(450 + index % 5 * 125L),
                BigDecimal.valueOf(index % 2 == 0 ? 180 : 0), BigDecimal.valueOf(index % 3 == 0 ? 320 : 0),
                BigDecimal.valueOf(240 + index % 4 * 130L));
    }
}
