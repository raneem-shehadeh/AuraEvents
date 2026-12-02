package org.example.event.controller.employee;

import org.example.event.controller.shared.EventDialogs;

import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;

import java.math.BigDecimal;
import java.time.LocalDateTime;

import org.example.event.model.Ticket;
import org.example.event.model.Event;

import org.example.event.controller.employee.EmployeeWorkspace.View;

public final class SellTicketController {
    private EmployeeWorkspace workspace;

    Runnable configure(EmployeeWorkspace workspace, View view) {
        this.workspace = workspace;
        return configure(view);
    }

    private Runnable configure(View view) {
        ComboBox<Event> event = view.get("saleEvent");
        ComboBox<String> type = view.get("ticketType"), payment = view.get("payment");
        TextField price = view.get("price"), buyer = view.get("buyer"), phone = view.get("phone");
        workspace.eventNames(event);
        Runnable details = () -> {
            Event selected = event.getValue();
            var plan = workspace.data.ticketPlan(selected);
            int sold = workspace.eventTickets(selected).size();
            view.text("selectedEventTitle", selected == null ? "Select an event" : selected.name());
            view.text("eventDate", selected == null ? "—" : EventDialogs.DATE.format(selected.date()));
            view.text("eventVenue", selected == null || selected.venue().isBlank() ? "—" : selected.venue());
            view.text("eventTime", workspace.eventTime(selected));
            view.text("eventCapacity", plan == null ? "—" : plan.capacity());
            view.text("eventSold", selected == null ? "—" : sold);
            view.text("eventRemaining", plan == null ? "—" : plan.capacity() - sold);
            view.text("eventStatus", selected == null ? "—" : selected.status());
        };
        event.valueProperty().addListener((observable, old, current) -> details.run());
        type.valueProperty().addListener((observable, old, current) -> price.setText(switch (current == null ? "" : current) {
            case "Regular" -> "50.00";
            case "VIP" -> "80.00";
            case "Student" -> "30.00";
            default -> "";
        }));
        Runnable clear = () -> {
            type.setValue(null);
            payment.setValue(null);
            price.clear();
            buyer.clear();
            phone.clear();
            view.text("saleFeedback", "");
            view.feedback("saleFeedback", false);
        };
        clear.run();
        view.button("clearButton").setOnAction(action -> {
            clear.run();
            event.setValue(null);
        });
        view.button("issueTicket").setOnAction(action -> {
            view.feedback("saleFeedback", false);
            Event selected = event.getValue();
            String amount = price.getText().strip();
            String name = buyer.getText().strip();
            String number = phone.getText().strip();
            var plan = workspace.data.ticketPlan(selected);
            if (selected == null || !workspace.upcoming().contains(selected) || !selected.status().equals("Confirmed")
                    || type.getValue() == null || payment.getValue() == null || name.isBlank()) {
                view.text("saleFeedback", "Choose an assigned, confirmed event, ticket type and payment method, then enter a buyer name.");
            } else if (!amount.matches("[0-9]{1,8}(\\.[0-9]{1,2})?") || new BigDecimal(amount).signum() <= 0) {
                view.text("saleFeedback", "Enter a positive ticket price.");
            } else if (!workspace.validPhone(number)) {
                view.text("saleFeedback", "Enter a phone number with 7 to 15 digits.");
            } else if (plan != null && workspace.eventTickets(selected).size() >= plan.capacity()) {
                view.text("saleFeedback", "This event is sold out.");
            } else {
                String barcode = workspace.data.barcode();
                workspace.data.tickets.add(new Ticket(barcode, selected.key(), selected.name(), workspace.employeeKey, name, number,
                        type.getValue(), new BigDecimal(amount), payment.getValue(), LocalDateTime.now(), null, null));
                clear.run();
                view.text("saleFeedback", "Ticket sold. Barcode: " + barcode);
                view.feedback("saleFeedback", true);
                details.run();
            }
        });
        return () -> {
            workspace.selectEvents(event, workspace.upcoming().stream().filter(value -> value.status().equals("Confirmed")).toList());
            details.run();
        };
    }

}
