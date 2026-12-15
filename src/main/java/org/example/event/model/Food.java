package org.example.event.model;

import org.example.event.util.SchemaValidation;

import java.math.BigDecimal;
import java.util.List;

public record Food(int foodId, String menuName, String category, BigDecimal costPerPerson, String description) {
    public Food {
        menuName = SchemaValidation.required(menuName, "a food menu name");
        if (!CATEGORIES.contains(category == null ? "" : category)) throw new IllegalArgumentException("Choose a food category.");
        SchemaValidation.money(costPerPerson);
        description = SchemaValidation.optional(description, "Description", 255);
    }

    public static final List<String> CATEGORIES = List.of("Breakfast", "Lunch", "Dinner", "Snacks");

    @Override public String toString() { return menuName; }
}
