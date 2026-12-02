package org.example.event.util;

import org.example.event.model.Client;
import org.example.event.model.Employee;
import org.example.event.model.Event;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

final class EventSampleData {
    static List<Event> create(LocalDate today, List<Client> clients, List<Employee> employees) {
        return List.of(
                event(1, "Olive Grove Wedding", today.plusDays(3), "Wedding", clients.get(2), employees.get(1), "Olive Grove Venue", 8500),
                event(2, "Local Makers Market", today.plusDays(6), "Community", clients.get(1), employees.get(2), "Cedar Hall", 3200),
                event(3, "Cedar Partners Reception", today.plusDays(8), "Corporate", clients.get(7), employees.get(1), "Cedar Hall", 6100),
                event(4, "Spring Garden Engagement", today.plusDays(12), "Private", clients.get(3), employees.get(5), "Garden House", 4200),
                event(5, "Community Arts Benefit", today.plusDays(16), "Community", clients.get(0), employees.get(6), "Canvas Arts Studio", 3800),
                event(6, "Studio Open House", today, "Community", clients.get(10), employees.get(1), "Canvas Arts Studio", 1900),
                event(7, "Hospitality Awards Dinner", today.plusDays(24), "Corporate", clients.get(5), employees.get(9), "Cedar Hall", 9600),
                event(8, "Family Heritage Celebration", today.plusDays(29), "Private", clients.get(4), employees.get(10), "Garden House", 2900),
                event(9, "Winter Choir Showcase", today, "Community", clients.get(11), employees.get(1), "Cedar Hall", 1600),
                event(10, "Young Makers Workshop", today.plusDays(2), "Community", clients.get(1), employees.get(1), "Canvas Arts Studio", 900, "Pending"),
                event(11, "Olive Harvest Dinner", today.plusDays(5), "Private", clients.get(8), employees.get(1), "Olive Grove Venue", 2700),
                event(12, "Hospitality Skills Forum", today.plusDays(7), "Corporate", clients.get(7), employees.get(1), "Cedar Hall", 5400),
                event(13, "Garden Vows Reception", today.plusDays(10), "Wedding", clients.get(2), employees.get(1), "Garden House", 7400),
                event(14, "Local Film Screening", today.plusDays(13), "Community", clients.get(10), employees.get(1), "Canvas Arts Studio", 1250, "Pending"),
                event(15, "Year-End Partner Lunch", today.plusDays(18), "Corporate", clients.get(5), employees.get(1), "Cedar Hall", 3900),
                event(16, "Family Milestone Dinner", today.plusDays(23), "Private", clients.get(4), employees.get(1), "Garden House", 2300),
                event(17, "Winter Photography Walk", today.plusDays(4), "Community", clients.get(15), employees.get(1), "Olive Grove Venue", 680, "Cancelled"),
                event(18, "Community Craft Evening", today.minusDays(6), "Community", clients.get(10), employees.get(1), "Canvas Arts Studio", 1120),
                event(19, "Regional Hospitality Forum", today.minusMonths(1), "Corporate", clients.get(7),
                        employees.get(2), "Cedar Hall", 5800),
                event(20, "Autumn Arts Reception", today.minusMonths(2), "Community", clients.get(10),
                        employees.get(6), "Canvas Arts Studio", 2400),
                event(21, "Olive Grove Anniversary", today.minusMonths(2).plusDays(2), "Private", clients.get(8),
                        employees.get(5), "Olive Grove Venue", 1900));
    }

    private static Event event(int id, String name, LocalDate date, String type, Client client, Employee employee,
                               String venue, int budget) {
        return event(id, name, date, type, client, employee, venue, budget, "Confirmed");
    }

    private static Event event(int id, String name, LocalDate date, String type, Client client, Employee employee,
                               String venue, int budget, String status) {
        return new Event(Event.formatId(id), name, date, status, type, client.key(), employee.key(),
                venue, BigDecimal.valueOf(budget));
    }
}
