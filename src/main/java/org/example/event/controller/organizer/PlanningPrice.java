package org.example.event.controller.organizer;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import org.example.event.util.SchemaValidation;

final class PlanningPrice {
    private final Map<Integer, BigDecimal> fees = new HashMap<>();

    BigDecimal fee(int eventId) {
        return fees.getOrDefault(eventId, BigDecimal.ZERO);
    }

    void setFee(int eventId, String text) {
        if (text.isEmpty() || text.equals(".")) {
            fees.remove(eventId);
            return;
        }
        if (text.startsWith(".")) text = "0" + text;
        if (text.endsWith(".")) text = text.substring(0, text.length() - 1);
        fees.put(eventId, SchemaValidation.money(text));
    }

    BigDecimal suggestedPrice(int eventId, BigDecimal actualExpenses) {
        return actualExpenses.add(fee(eventId));
    }
}
