package org.example.event.util;

import org.example.event.model.Speaker;
import org.example.event.model.DJ;
import org.example.event.model.Food;
import org.example.event.model.Venue;

import java.math.BigDecimal;
import java.util.List;

final class OrganizerSampleData {
    private OrganizerSampleData() {}

    static List<Venue> venues() {
        return List.of(new Venue("Cedar Hall", "Ramallah", "Al-Masyoun", 220, BigDecimal.valueOf(900)),
                new Venue("Garden House", "Bethlehem", "Beit Jala Road", 120, BigDecimal.valueOf(700)),
                new Venue("Canvas Arts Studio", "Ramallah", "Old Town", 100, BigDecimal.valueOf(550)),
                new Venue("Olive Grove Venue", "Hebron", "Halhul Road", 200, BigDecimal.valueOf(1000)),
                new Venue("Hillside Pavilion", "Bethlehem", "Cremisan Road", 160, BigDecimal.valueOf(850)),
                new Venue("Jasmine Conference Centre", "Nablus", "Rafidia", 280, BigDecimal.valueOf(1200)));
    }

    static List<Speaker> speakers() {
        return List.of(new Speaker(1, "Dr. Leen Awad", "Sustainability", "2025550172", "leen@example.com", "Green Cities Lab"),
                new Speaker(2, "Omar Nassar", "Entrepreneurship", "2025550173", "omar@example.com", "Cedar Partners"));
    }

    static List<DJ> djs() {
        return List.of(new DJ(1, "Ahmad Khalil", "DJ Cedar", "2025550174", "Arabic and pop", BigDecimal.valueOf(140)),
                new DJ(2, "Rana Qasem", "Rana Q", "2025550175", "House", BigDecimal.valueOf(180)));
    }

    static List<Food> foods() {
        return List.of(new Food(1, "Event Lunch", "Lunch", BigDecimal.valueOf(45), "Seasonal mains and salads"),
                new Food(2, "Classic Breakfast", "Breakfast", BigDecimal.valueOf(25), "Pastries, fruit and coffee"));
    }
}
