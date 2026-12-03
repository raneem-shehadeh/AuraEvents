package org.example.event.util;

import org.example.event.model.Client;
import org.example.event.model.Venue;
import java.time.LocalTime;
import java.math.RoundingMode;
import org.example.event.model.Event;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

final class EventSampleData {
    static List<Event> create(LocalDate today, List<Client> clients, List<Venue> venues, Integer organizer, Integer alternate) {
        return List.of(
                event(organizer, alternate, 1, "Olive Grove Wedding", today.plusDays(3), "Wedding", clients.get(2), venues, "Olive Grove Venue", 8500),
                event(organizer, alternate, 2, "Local Makers Market", today.plusDays(6), "Community", clients.get(1), venues, "Cedar Hall", 3200),
                event(organizer, alternate, 3, "Cedar Partners Reception", today.plusDays(8), "Corporate", clients.get(7), venues, "Cedar Hall", 6100),
                event(organizer, alternate, 4, "Spring Garden Engagement", today.plusDays(12), "Private", clients.get(3), venues, "Garden House", 4200),
                event(organizer, alternate, 5, "Community Arts Benefit", today.plusDays(16), "Community", clients.get(0), venues, "Canvas Arts Studio", 3800),
                event(organizer, alternate, 6, "Studio Open House", today, "Community", clients.get(10), venues, "Canvas Arts Studio", 1900),
                event(organizer, alternate, 7, "Hospitality Awards Dinner", today.plusDays(24), "Corporate", clients.get(5), venues, "Cedar Hall", 9600),
                event(organizer, alternate, 8, "Family Heritage Celebration", today.plusDays(29), "Private", clients.get(4), venues, "Garden House", 2900),
                event(organizer, alternate, 9, "Winter Choir Showcase", today, "Community", clients.get(11), venues, "Cedar Hall", 1600),
                event(organizer, alternate, 10, "Young Makers Workshop", today.plusDays(2), "Community", clients.get(1), venues, "Canvas Arts Studio", 900, "Planning"),
                event(organizer, alternate, 11, "Olive Harvest Dinner", today.plusDays(5), "Private", clients.get(8), venues, "Olive Grove Venue", 2700),
                event(organizer, alternate, 12, "Hospitality Skills Forum", today.plusDays(7), "Corporate", clients.get(7), venues, "Cedar Hall", 5400),
                event(organizer, alternate, 13, "Garden Vows Reception", today.plusDays(10), "Wedding", clients.get(2), venues, "Garden House", 7400),
                event(organizer, alternate, 14, "Local Film Screening", today.plusDays(13), "Community", clients.get(10), venues, "Canvas Arts Studio", 1250, "Planning"),
                event(organizer, alternate, 15, "Year-End Partner Lunch", today.plusDays(18), "Corporate", clients.get(5), venues, "Cedar Hall", 3900),
                event(organizer, alternate, 16, "Family Milestone Dinner", today.plusDays(23), "Private", clients.get(4), venues, "Garden House", 2300),
                event(organizer, alternate, 17, "Winter Photography Walk", today.plusDays(4), "Community", clients.get(15), venues, "Olive Grove Venue", 680, "Cancelled"),
                event(organizer, alternate, 18, "Community Craft Evening", today.minusDays(6), "Community", clients.get(10), venues, "Canvas Arts Studio", 1120, "Completed"),
                event(organizer, alternate, 19, "Regional Hospitality Forum", today.minusMonths(1), "Corporate", clients.get(7),
                        venues, "Cedar Hall", 5800),
                event(organizer, alternate, 20, "Autumn Arts Reception", today.minusMonths(2), "Community", clients.get(10),
                        venues, "Canvas Arts Studio", 2400),
                event(organizer, alternate, 21, "Olive Grove Anniversary", today.minusMonths(2).plusDays(2), "Private", clients.get(8),
                        venues, "Olive Grove Venue", 1900));
    }

    private static Event event(Integer organizer, Integer alternate, int id, String name, LocalDate date, String type, Client client, List<Venue> venues,
                               String venue, int budget) {
        return event(organizer, alternate, id, name, date, type, client, venues, venue, budget, "Confirmed");
    }

    private static Event event(Integer organizer, Integer alternate, int id, String name, LocalDate date, String type, Client client, List<Venue> venues,
                               String venue, int budget, String status) {
        int index = id - 1;
        BigDecimal amount = BigDecimal.valueOf(budget);
        BigDecimal paid = switch (index % 3) {
            case 0 -> amount;
            case 1 -> amount.divide(BigDecimal.TWO, 2, RoundingMode.HALF_UP);
            default -> BigDecimal.ZERO;
        };
        var location = venues.stream().filter(row -> row.name().equals(venue)).findFirst().orElseThrow();
        boolean evening = "Wedding".equals(type) || "Private".equals(type);
        return new Event(id, name, date, status, client.key(), location.venueId(),
                List.of(0, 1, 4, 5, 9, 16, 18).contains(index) ? organizer : alternate, amount,
                BigDecimal.valueOf(450 + index % 5 * 125L), paid,
                LocalTime.of(evening ? 17 : "Corporate".equals(type) ? 9 : 10, 0),
                LocalTime.of(evening ? 22 : "Corporate".equals(type) ? 16 : 17, 0));
    }
}

