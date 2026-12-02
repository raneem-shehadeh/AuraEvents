package org.example.event.util;

import org.example.event.model.Client;
import org.example.event.model.ManagerProfile;
import org.example.event.model.Employee;
import org.example.event.model.Event;
import org.example.event.model.EventCosts;
import org.example.event.model.Ticket;
import org.example.event.model.TicketPlan;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.UUID;

public final class ApplicationData {
    public final List<Client> clients;
    public final List<Employee> employees;
    public final List<Event> events;
    public final List<Ticket> tickets = new ArrayList<>();
    private final Map<UUID, EventCosts> eventCosts = new HashMap<>();
    private final List<String> venueCatalog;
    private final Map<UUID, TicketPlan> ticketPlans = new HashMap<>();
    private final UUID employeeAccountKey;
    private int nextTicket = 1001;
    private ManagerProfile managerProfile =
            new ManagerProfile("Raneem", "Shehadeh", "raneem@example.com", "2025550112", "Operations", "");

    public ManagerProfile managerProfile() {
        return managerProfile;
    }

    public void setManagerProfile(ManagerProfile profile) {
        managerProfile = profile;
    }

    public ApplicationData() {
        LocalDate today = LocalDate.now();
        clients = new ArrayList<>(ClientSampleData.create(today));
        employees = new ArrayList<>(EmployeeSampleData.create(today));
        employeeAccountKey = employees.stream().filter(employee -> employee.id().equals(EmployeeSampleData.DEMO_EMPLOYEE_ID))
                .findFirst().orElseThrow().key();
        events = new ArrayList<>(EventSampleData.create(today, clients, employees));
        var venues = new TreeSet<String>();
        venues.add("Jasmine Conference Centre");
        venues.add("Hillside Pavilion");
        for (int index = 0; index < events.size(); index++) {
            Event event = events.get(index);
            eventCosts.put(event.key(), FinanceSampleData.forEvent(event, index));
            venues.add(event.venue());
            TicketPlan plan = switch (event.type()) {
                case "Wedding", "Private" -> new TicketPlan(LocalTime.of(17, 0), LocalTime.of(22, 0), 150);
                case "Corporate" -> new TicketPlan(LocalTime.of(9, 0), LocalTime.of(16, 0), 180);
                default -> new TicketPlan(LocalTime.of(10, 0), LocalTime.of(17, 0), 120);
            };
            ticketPlans.put(event.key(), plan);
        }
        venueCatalog = List.copyOf(venues);
        LocalDateTime now = LocalDateTime.now().withSecond(0).withNano(0);
        seedTicket("EV-006", "Rana Nassar", "2025550160", "Regular", 50, "Cash", now, null);
        seedTicket("EV-006", "Maya Saleh", "2025550161", "VIP", 80, "POS", now, now);
        seedTicket("EV-006", "Yara Mansour", "2025550162", "Student", 30, "POS", now, now);
        seedTicket("EV-009", "Jana Odeh", "2025550163", "Student", 30, "Cash", now, null);
        seedTicket("EV-009", "Tariq Nassar", "2025550164", "Regular", 50, "POS", now, null);
        seedTicket("EV-009", "Dalia Karim", "2025550165", "Regular", 50, "Cash", now, now);
        seedTicket("EV-001", "Salma Hamdan", "2025550166", "VIP", 80, "POS", now.minusDays(1), null);
        seedTicket("EV-012", "Karim Abbas", "2025550167", "Regular", 50, "Cheque", now.minusDays(2), null);
        seedTicket("EV-018", "Nour Saleh", "2025550168", "Student", 30, "Cash", now.minusDays(7), now.minusDays(6));
        seedTicket("EV-002", "Leen Haddad", "2025550170", "Regular", 50, "POS", now.minusDays(1), null,
                employees.get(2).key());
        seedTicket("EV-005", "Omar Salameh", "2025550171", "VIP", 80, "Cash", now.minusDays(2), null,
                employees.get(6).key());
    }

    private void seedTicket(String eventId, String buyer, String phone, String type, int price, String payment,
                            LocalDateTime soldAt, LocalDateTime checkedAt) {
        seedTicket(eventId, buyer, phone, type, price, payment, soldAt, checkedAt, employeeAccountKey);
    }

    private void seedTicket(String eventId, String buyer, String phone, String type, int price, String payment,
                            LocalDateTime soldAt, LocalDateTime checkedAt, UUID seller) {
        var event = events.stream().filter(value -> value.id().equals(eventId)).findFirst().orElseThrow();
        tickets.add(new Ticket(barcode(), event.key(), event.name(), seller, buyer, phone, type,
                BigDecimal.valueOf(price), payment, soldAt, checkedAt, checkedAt == null ? null : seller));
    }

    public Employee employeeAccount() {
        return employees.stream().filter(employee -> employee.key().equals(employeeAccountKey)).findFirst().orElse(null);
    }

    public String barcode() {
        return "AUR-" + nextTicket++;
    }

    public EventCosts eventCosts(UUID eventKey) {
        return eventCosts.getOrDefault(eventKey, EventCosts.ZERO);
    }

    public List<String> venueCatalog() {
        return venueCatalog;
    }

    public TicketPlan ticketPlan(Event event) {
        return event == null ? null : ticketPlans.get(event.key());
    }

}
