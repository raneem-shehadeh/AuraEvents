package org.example.event.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class FinanceSnapshot {
    private FinanceSnapshot() {}

    public record Row(int id, String title, LocalDate date, String status, int clientId, String client,
                      BigDecimal budget, EventCosts costs, BigDecimal remaining, String paymentStatus,
                      BigDecimal expenses, BigDecimal ticketRevenue, BigDecimal profit) {
        public String displayId() { return Event.formatId(id); }
        public BigDecimal revenue() { return costs.clientPaid().add(ticketRevenue); }
        public Preview preview() { return new Preview(id, clientId, client, title, status, budget, costs.clientPaid()); }
    }

    public record Preview(int eventId, int clientId, String client, String title, String status,
                          BigDecimal budget, BigDecimal paid) {}
    public record Payment(BigDecimal paid, String status) {}
    public record Choice(int id, String title, boolean hasBookings) {
        @Override public String toString() { return title; }
    }
    public record SpeakerCost(String name, LocalTime time, String topic, BigDecimal fee) {}
    public record DjCost(String name, LocalTime start, LocalTime end, BigDecimal cost) {}
    public record FoodCost(String menu, LocalTime time, int servings, BigDecimal unitCost, BigDecimal total) {}
    public record Vendors(List<Choice> choices, Choice selected, List<SpeakerCost> speakers,
                          List<DjCost> djs, List<FoodCost> food) {
        public Vendors {
            choices = List.copyOf(choices);
            speakers = List.copyOf(speakers);
            djs = List.copyOf(djs);
            food = List.copyOf(food);
        }
    }
    public record SalesGroup(int eventId, String event, String type, String method, long sold, long attended,
                             BigDecimal revenue) {}
    public record Sales(List<Choice> choices, List<SalesGroup> groups) {
        public Sales {
            choices = List.copyOf(choices);
            groups = List.copyOf(groups);
        }
    }
}
