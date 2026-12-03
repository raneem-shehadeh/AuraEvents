package org.example.event.util;

import org.example.event.model.Client;
import org.example.event.model.Employee;
import org.example.event.model.Role;
import org.example.event.model.Event;
import org.example.event.model.EventCosts;
import org.example.event.model.Venue;
import org.example.event.model.Speaker;
import org.example.event.model.DJ;
import org.example.event.model.Food;
import org.example.event.model.EventSpeaker;
import org.example.event.model.Ticket;
import org.example.event.model.User;
import java.util.Collections;
import java.util.Objects;
import java.util.function.Function;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.HashSet;
import java.util.HexFormat;
import java.security.SecureRandom;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;

public final class ApplicationData {
    private static final SecureRandom BARCODE_RANDOM = new SecureRandom();
    private final Set<String> issuedBarcodes = new HashSet<>();
    final ObservableList<Client> clientsStore = FXCollections.observableArrayList();
    public final ObservableList<Client> clients = FXCollections.unmodifiableObservableList(clientsStore);
    final ObservableList<Employee> employeesStore = FXCollections.observableArrayList();
    public final ObservableList<Employee> employees = FXCollections.unmodifiableObservableList(employeesStore);
    final ObservableList<Event> eventsStore = FXCollections.observableArrayList();
    public final ObservableList<Event> events = FXCollections.unmodifiableObservableList(eventsStore);
    final List<Ticket> ticketsStore = new ArrayList<>();
    public final List<Ticket> tickets = Collections.unmodifiableList(ticketsStore);
    public static final String DEMO_ORGANIZER_ID = "1234567892";
    public static final int DEMO_ACCOUNTANT_ID = 1234567893;
    final List<Venue> venuesStore = new ArrayList<>(OrganizerSampleData.venues());
    public final List<Venue> venues = Collections.unmodifiableList(venuesStore);
    final List<Speaker> speakersStore = new ArrayList<>(OrganizerSampleData.speakers());
    public final List<Speaker> speakers = Collections.unmodifiableList(speakersStore);
    final List<DJ> djsStore = new ArrayList<>(OrganizerSampleData.djs());
    public final List<DJ> djs = Collections.unmodifiableList(djsStore);
    final List<Food> foodsStore = new ArrayList<>(OrganizerSampleData.foods());
    public final List<Food> foods = Collections.unmodifiableList(foodsStore);
    public final EventPlanning planning = new EventPlanning(this);
    final Session session;
    private final Integer organizerAccountKey;
    private final Integer employeeAccountKey;
    public Employee staff(Integer key) {
        return employees.stream().filter(user -> user.key().equals(key)).findFirst().orElse(null);
    }

    public String profileError(Employee current, String first, String last, String email, String phone) {
        if (first.isBlank() || last.isBlank() || !email.matches("[^\\s@]+@[^\\s@]+\\.[^\\s@]+")
                || !phone.matches("\\+?[0-9(). -]+") || !phone.replaceAll("[^0-9]", "").matches("[0-9]{7,15}")) {
            return "Enter a first name, last name, valid email and phone number.";
        }
        return employees.stream().anyMatch(user -> (current == null || !user.key().equals(current.key()))
                && user.email().equalsIgnoreCase(email)) ? "This email address is already in use." : "";
    }

    public void saveProfile(Employee current, String first, String last, String email, String phone) {
        Employee actor = requireRole(Role.values());
        if (!actor.equals(current)) throw new IllegalArgumentException("You may edit only your own current profile.");
        String error = profileError(actor, first, last, email, phone);
        if (!error.isEmpty()) throw new IllegalArgumentException(error);
        employeesStore.set(employees.indexOf(current), current.withProfile(first, last, email, phone));
    }

    public ApplicationData() {
        this(new Session());
    }

    ApplicationData(Session session) {
        this.session = session;
        LocalDate today = LocalDate.now();
        clientsStore.setAll(ClientSampleData.create());
        employeesStore.setAll(EmployeeSampleData.create(today));
        employeeAccountKey = employees.stream().filter(employee -> employee.id().equals(EmployeeSampleData.DEMO_EMPLOYEE_ID))
                .findFirst().orElseThrow().key();
        Employee organizer = new Employee(Integer.valueOf(DEMO_ORGANIZER_ID), "Yasmeen", "Arafat", "yasmeen.arafat@example.com",
                "2025550176", Role.ORGANIZER, today.minusYears(2), true, null);
        employeesStore.add(organizer);
        employeesStore.add(new Employee(1234567890, "Raneem", "Shehadeh", "raneem@example.com",
                "2025550112", Role.MANAGER, today.minusYears(3), true, null));
        employeesStore.add(new Employee(DEMO_ACCOUNTANT_ID, "Nagham", "Dwikat", "nagham.dwikat@example.com",
                "2025550183", Role.ACCOUNTANT, today.minusYears(2), true, null));
        organizerAccountKey = organizer.key();
        Employee alternate = employees.stream().filter(employee -> !employee.key().equals(organizerAccountKey)
                && employee.accountRole() == Role.ORGANIZER && employee.isActive()).findFirst().orElseThrow();
        eventsStore.setAll(EventSampleData.create(today, clients, venues, organizer.key(), alternate.key()));
        planning.seedSpeakerBooking(new EventSpeaker(events.get(1).key(), speakers.getFirst().speakerId(), LocalTime.of(11, 0),
                        "Local entrepreneurship panel", BigDecimal.valueOf(250)));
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
                            LocalDateTime soldAt, LocalDateTime checkedAt, Integer seller) {
        var event = events.stream().filter(value -> value.id().equals(eventId)).findFirst().orElseThrow();
        ticketsStore.add(new Ticket(barcode(), event.key(), seller, buyer, phone, type,
                BigDecimal.valueOf(price), payment, soldAt, checkedAt));
    }

    public Employee employeeAccount() {
        return employees.stream().filter(employee -> employee.key().equals(employeeAccountKey)).findFirst().orElse(null);
    }

    public Employee organizerAccount() {
        return employees.stream().filter(employee -> employee.key().equals(organizerAccountKey)).findFirst().orElse(null);
    }

    public static boolean canSell(Event event, LocalDateTime now) {
        return event != null && "Confirmed".equals(event.status()) && now.isBefore(event.date().atTime(event.endTime()));
    }

    public static boolean canCheckIn(Event event, LocalDateTime now) {
        return canSell(event, now) && !now.isBefore(event.date().atTime(event.startTime()));
    }

    public Ticket sellTicket(Event event, Integer sellerId, String buyer, String phone, String type,
                             BigDecimal price, String payment, LocalDateTime now) {
        Employee seller = requireActor(sellerId, Role.EMPLOYEE);
        Venue venue = venueFor(event);
        if (!events.contains(event) || !canSell(event, now) || venue == null) {
            throw new IllegalArgumentException("Choose an eligible confirmed event.");
        }
        if (tickets.stream().filter(ticket -> ticket.eventKey().equals(event.key())).count() >= venue.capacity()) {
            throw new IllegalArgumentException("This event is sold out.");
        }
        SchemaValidation.required(buyer, "a buyer name");
        SchemaValidation.required(phone, "a buyer phone number");
        SchemaValidation.money(price);
        if (!List.of("Regular", "VIP", "Student").contains(type) || !List.of("Cash", "POS", "Cheque").contains(payment)) {
            throw new IllegalArgumentException("Choose a valid ticket type and payment method.");
        }
        Ticket ticket = new Ticket(barcode(), event.key(), seller.key(), buyer, phone, type, price, payment, now, null);
        ticketsStore.add(ticket);
        return ticket;
    }

    public boolean checkIn(Ticket ticket, Integer staffId, LocalDateTime now) {
        if (!isActor(staffId, Role.EMPLOYEE)
                || ticket == null || ticket.isAttended() || now.isBefore(ticket.soldAt())
                || events.stream().noneMatch(event -> event.key().equals(ticket.eventKey()) && canCheckIn(event, now))) {
            return false;
        }
        int index = tickets.indexOf(ticket);
        if (index < 0) return false;
        ticketsStore.set(index, ticket.checkIn(now));
        return true;
    }

    public synchronized Event recordClientPayment(Integer actorId, Integer eventId, BigDecimal expectedPaid, BigDecimal amount) {
        requireActor(actorId, Role.ACCOUNTANT);
        Event event = events.stream().filter(row -> row.key().equals(eventId)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Select an existing event."));
        SchemaValidation.money(amount);
        if (amount.signum() <= 0) throw new IllegalArgumentException("Enter a positive payment amount.");
        if (expectedPaid == null || event.clientPaidAmount().compareTo(expectedPaid) != 0) {
            throw new IllegalArgumentException("The paid amount changed. Review the updated balance and try again.");
        }
        BigDecimal cumulative = SchemaValidation.money(event.clientPaidAmount().add(amount));
        Event updated = event.withClientPaidAmount(cumulative);
        eventsStore.set(events.indexOf(event), updated);
        return updated;
    }

    Employee requireActor(Integer id, Role role) {
        Employee account = requireRole(role);
        if (!account.key().equals(id)) throw new IllegalArgumentException("The acting account does not match the current session.");
        return account;
    }

    private boolean isActor(Integer id, Role role) {
        try {
            requireActor(id, role);
            return true;
        } catch (IllegalArgumentException denied) {
            return false;
        }
    }

    Employee requireRole(Role... allowed) {
        User user = session.user();
        Employee account = user == null ? null : staff(user.employeeKey());
        if (account == null || !account.isActive() || account.accountRole() != user.role()
                || !List.of(allowed).contains(account.accountRole())) {
            throw new IllegalArgumentException("The current account is not authorized for this operation.");
        }
        return account;
    }

    public void saveStaff(Employee previous, Employee updated) {
        requireRole(Role.MANAGER);
        if (updated.accountRole() == Role.MANAGER || (previous != null && previous.accountRole() == Role.MANAGER)) {
            throw new IllegalArgumentException("Manager accounts cannot be changed in Employees.");
        }
        String error = profileError(previous, updated.firstName(), updated.lastName(), updated.email(), updated.phone());
        if (!error.isEmpty()) throw new IllegalArgumentException(error);
        if (updated.hireDate() == null || updated.hireDate().isAfter(LocalDate.now())) {
            throw new IllegalArgumentException("Choose a hire date no later than today.");
        }
        if (previous == null && (updated.passwordHash() == null || updated.passwordHash().isBlank())) {
            throw new IllegalArgumentException("Set an initial password for the new account.");
        }
        if (previous != null && previous.accountRole() != updated.accountRole() && planning.preventsRoleChange(previous)) {
            throw new IllegalArgumentException("This role is tied to existing events or ticket sales.");
        }
        if (previous != null && !Objects.equals(previous.passwordHash(), updated.passwordHash())) {
            throw new IllegalArgumentException("Staff editing cannot change an existing credential.");
        }
        saveRecord(employeesStore, previous, updated, Employee::key);
    }

    public void setStaffActive(Employee previous, boolean active) {
        saveStaff(previous, previous.withActive(active));
    }

    public void saveClient(Client previous, Client updated) {
        requireRole(Role.MANAGER, Role.ORGANIZER);
        SchemaValidation.required(updated.name(), "a client name");
        SchemaValidation.required(updated.phone(), "a phone number");
        SchemaValidation.required(updated.email(), "an email address");
        SchemaValidation.required(updated.address(), "an address");
        SchemaValidation.required(updated.contact(), "a contact person");
        saveRecord(clientsStore, previous, updated, Client::key);
    }

    public void deleteClient(Client client) {
        requireRole(Role.MANAGER);
        if (events.stream().anyMatch(event -> client.key().equals(event.clientKey()))) {
            throw new IllegalArgumentException("This client is referenced by an event.");
        }
        if (!clientsStore.remove(client)) throw new IllegalArgumentException("Select a current client.");
    }

    public void saveVenue(Venue previous, Venue updated) {
        requireRole(Role.ORGANIZER);
        if (previous != null && !previous.name().equals(updated.name())) {
            throw new IllegalArgumentException("An existing venue name cannot be changed.");
        }
        SchemaValidation.required(updated.name(), "a venue name");
        SchemaValidation.required(updated.city(), "a city");
        SchemaValidation.required(updated.address(), "an address");
        SchemaValidation.money(updated.rentalCost());
        if (updated.capacity() < 1 || events.stream().filter(event -> event.venueId() == updated.venueId())
                .anyMatch(event -> tickets.stream().filter(ticket -> ticket.eventKey().equals(event.key())).count() > updated.capacity())) {
            throw new IllegalArgumentException("Capacity must be positive and cover the tickets already sold.");
        }
        saveRecord(venuesStore, previous, updated, Venue::venueId);
    }

    public void saveSpeaker(Speaker previous, Speaker updated) {
        requireRole(Role.ORGANIZER);
        saveRecord(speakersStore, previous, updated, Speaker::speakerId);
    }

    public void saveDJ(DJ previous, DJ updated) {
        requireRole(Role.ORGANIZER);
        saveRecord(djsStore, previous, updated, DJ::djId);
    }

    public void saveFood(Food previous, Food updated) {
        requireRole(Role.ORGANIZER);
        saveRecord(foodsStore, previous, updated, Food::foodId);
    }

    static <T> void saveRecord(List<T> rows, T previous, T updated, Function<T, Integer> id) {
        if (previous == null) {
            if (rows.stream().anyMatch(row -> id.apply(updated).equals(id.apply(row)))) {
                throw new IllegalArgumentException("This record already exists.");
            }
            rows.add(updated);
        } else {
            int index = rows.indexOf(previous);
            if (index < 0 || !Objects.equals(id.apply(previous), id.apply(updated))) {
                throw new IllegalArgumentException("Select a current record.");
            }
            rows.set(index, updated);
        }
    }

    public List<Ticket> salesBy(Integer staffId) {
        return tickets.stream().filter(ticket -> staffId.equals(ticket.seller())).toList();
    }

    public String barcode() {
        String barcode;
        do {
            byte[] random = new byte[16];
            BARCODE_RANDOM.nextBytes(random);
            barcode = "AUR-" + HexFormat.of().withUpperCase().formatHex(random);
        } while (!issuedBarcodes.add(barcode));
        return barcode;
    }

    public EventCosts eventCosts(Integer eventKey) {
        return events.stream().filter(event -> event.key().equals(eventKey)).findFirst()
                .map(planning::costs).orElse(EventCosts.ZERO);
    }

    public Venue venueFor(Event event) {
        return event == null ? null : venues.stream().filter(venue -> venue.venueId() == event.venueId())
                .findFirst().orElse(null);
    }

}
