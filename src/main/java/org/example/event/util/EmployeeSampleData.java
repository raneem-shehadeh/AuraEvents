package org.example.event.util;

import org.example.event.model.Employee;
import org.example.event.model.Role;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

public final class EmployeeSampleData {
    static final String DEMO_EMPLOYEE_ID = "1234567891";

    static List<Employee> create(LocalDate today) {
        String[] names = {
                "Lina Nassar", "Lana Shouli", "Omar Hassan", "Sara Barakat", "Nour Saleh",
                "Adam Odeh", "Sami Younis", "Dina Farah", "Hala Amin", "Reem Abbas",
                "Leila Mansour", "Amani Harb", "Yousef Issa", "Nadia Salim", "Lama Jaber",
                "Nabil Hamdan", "Fadi Awad", "Tala Darwish"
        };
        return IntStream.range(0, names.length).mapToObj(index -> {
            String[] name = names[index].split(" ", 2);
            String email = names[index].toLowerCase(Locale.ROOT).replace(' ', '.') + "@example.test";
            LocalDate hired = index < 5
                    ? today.withDayOfYear(Math.max(1, today.getDayOfYear() - index * 20))
                    : today.minusYears(1 + index % 3).minusDays(index * 9L);
            return new Employee(index == 1 ? Integer.parseInt(DEMO_EMPLOYEE_ID) : DemoIds.next(), name[0], name[1], email,
                    String.format(Locale.ROOT, "20255501%02d", 40 + index),
                    index >= 1 && index <= 2 || index == 6 ? Role.EMPLOYEE : index % 4 == 0 ? Role.ACCOUNTANT : Role.ORGANIZER, hired,
                    index % 6 != 5, null);
        }).toList();
    }
}
