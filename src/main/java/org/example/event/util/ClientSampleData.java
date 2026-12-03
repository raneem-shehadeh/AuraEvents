package org.example.event.util;

import org.example.event.model.Client;

import java.util.List;
import java.util.Locale;

public final class ClientSampleData {
    static List<Client> create() {
        return List.of(
                client(1, "Raneem Shehadeh", "raneem.shehadeh", "Hebron", "Raneem Shehadeh"),
                client(2, "Dream Events", "bookings.dream", "Ramallah", "Lina Nassar"),
                client(3, "Blossom Weddings", "blossom.weddings", "Bethlehem", "Maya Khalil"),
                client(4, "Moments Co.", "moments.co", "Nablus", "Omar Hassan"),
                client(5, "Happy Occasions", "happy.occasions", "Hebron", "Sara Barakat"),
                client(6, "Elegant Plans", "elegant.plans", "Jericho", "Nour Saleh"),
                client(7, "Star Events", "star.events", "Ramallah", "Adam Odeh"),
                client(8, "Cedar Partners", "cedar.partners", "Bethlehem", "Sami Younis"),
                client(9, "Olive Grove Venue", "olive.grove", "Hebron", "Dina Farah"),
                client(10, "Iris Catering", "iris.catering", "Nablus", "Hala Amin"),
                client(11, "Canvas Arts Studio", "canvas.arts", "Ramallah", "Reem Abbas"),
                client(12, "Leila Mansour", "leila.mansour", "Jericho", "Leila Mansour"),
                client(13, "Amani Harb", "amani.harb", "Hebron", "Amani Harb"),
                client(14, "Garden House", "garden.house", "Bethlehem", "Yousef Issa"),
                client(15, "Nadia Salim", "nadia.salim", "Nablus", "Nadia Salim"),
                client(16, "Mosaic Collective", "mosaic.collective", "Ramallah", "Lama Jaber"),
                client(17, "Nabil Hamdan", "nabil.hamdan", "Jericho", "Nabil Hamdan"),
                client(18, "Silver Lantern", "silver.lantern", "Hebron", "Fadi Awad"));
    }

    private static Client client(int number, String name, String email, String address,
                                 String contact) {
        String phone = String.format(Locale.ROOT, "20255501%02d", number);
        return new Client(number, name, phone, email + "@example.test", address, contact);
    }
}
