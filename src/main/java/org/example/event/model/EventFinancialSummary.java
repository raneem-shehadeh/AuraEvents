package org.example.event.model;

import java.math.BigDecimal;

public record EventFinancialSummary(Event event, EventCosts costs, BigDecimal ticketRevenue) {
    public BigDecimal budget() {
        return event.budget() == null ? BigDecimal.ZERO : event.budget();
    }

    public BigDecimal remaining() {
        return budget().subtract(costs.clientPaid());
    }

    public BigDecimal revenue() {
        return costs.clientPaid().add(ticketRevenue);
    }

    public BigDecimal profit() {
        return revenue().subtract(costs.expenses());
    }

    public String paymentStatus() {
        if (remaining().signum() <= 0) return "Paid";
        return costs.clientPaid().signum() == 0 ? "Unpaid" : "Partial";
    }
}
