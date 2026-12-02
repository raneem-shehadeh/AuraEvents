package org.example.event.util;

import org.example.event.model.Client;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;

public final class ClientSampleData {
    static List<Client> create(LocalDate today) {
        return List.of(
                client(today, 1, "Raneem Shehadeh", "raneem.shehadeh", "Hebron", "Raneem Shehadeh", 2, Client.ACTIVE, 38),
                client(today, 2, "Dream Events", "bookings.dream", "Ramallah", "Lina Nassar", 5, Client.ACTIVE, 120),
                client(today, 3, "Blossom Weddings", "blossom.weddings", "Bethlehem", "Maya Khalil", 4, Client.ACTIVE, 92),
                client(today, 4, "Moments Co.", "moments.co", "Nablus", "Omar Hassan", 4, Client.ACTIVE, 90),
                client(today, 5, "Happy Occasions", "happy.occasions", "Hebron", "Sara Barakat", 1, Client.ACTIVE, 2),
                client(today, 6, "Elegant Plans", "elegant.plans", "Jericho", "Nour Saleh", 1, Client.ACTIVE, 5),
                client(today, 7, "Star Events", "star.events", "Ramallah", "Adam Odeh", 1, Client.ACTIVE, 8),
                client(today, 8, "Cedar Partners", "cedar.partners", "Bethlehem", "Sami Younis", 3, Client.ACTIVE, 65),
                client(today, 9, "Olive Grove Venue", "olive.grove", "Hebron", "Dina Farah", 2, Client.ACTIVE, 74),
                client(today, 10, "Iris Catering", "iris.catering", "Nablus", "Hala Amin", 2, Client.INACTIVE, 83),
                client(today, 11, "Canvas Arts Studio", "canvas.arts", "Ramallah", "Reem Abbas", 0, Client.INACTIVE, 54),
                client(today, 12, "Leila Mansour", "leila.mansour", "Jericho", "Leila Mansour", 1, Client.ACTIVE, 47),
                client(today, 13, "Amani Harb", "amani.harb", "Hebron", "Amani Harb", 0, Client.INACTIVE, 36),
                client(today, 14, "Garden House", "garden.house", "Bethlehem", "Yousef Issa", 2, Client.ACTIVE, 31),
                client(today, 15, "Nadia Salim", "nadia.salim", "Nablus", "Nadia Salim", 1, Client.ACTIVE, 28),
                client(today, 16, "Mosaic Collective", "mosaic.collective", "Ramallah", "Lama Jaber", 1, Client.INACTIVE, 24),
                client(today, 17, "Nabil Hamdan", "nabil.hamdan", "Jericho", "Nabil Hamdan", 0, Client.INACTIVE, 20),
                client(today, 18, "Silver Lantern", "silver.lantern", "Hebron", "Fadi Awad", 1, Client.ACTIVE, 14));
    }

    private static Client client(LocalDate today, int number, String name, String email, String address,
                                 String contact, int events, String status, int daysAgo) {
        String suffix = String.format(Locale.ROOT, "%03d", number);
        String phone = String.format(Locale.ROOT, "20255501%02d", number);
        return new Client("C-" + suffix, name, phone, email + "@example.test", address, contact,
                events, status, today.minusDays(daysAgo));
    }
}
