package org.example.event.controller.employee;

import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.StatusBadgeCell;

import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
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
            var venue = workspace.data.venueFor(selected);
            int sold = workspace.eventTickets(selected).size();
            view.text("selectedEventTitle", selected == null ? "Select an event" : selected.name());
            view.text("eventDate", selected == null ? "—" : EventDialogs.DATE.format(selected.date()));
            view.text("eventVenue", venue == null ? "—" : venue.name());
            view.text("eventTime", workspace.eventTime(selected));
            view.text("eventCapacity", venue == null ? "—" : venue.capacity());
            view.text("eventSold", selected == null ? "—" : sold);
            view.text("eventRemaining", venue == null ? "—" : venue.capacity() - sold);
            Label status = view.get("eventStatus");
            StatusBadgeCell.styleBadge(status, selected == null ? "—" : selected.status());
            status.getStyleClass().add("internal-standalone-status");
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
            var venue = workspace.data.venueFor(selected);
            if (!org.example.event.util.ApplicationData.canSell(selected, LocalDateTime.now()) || venue == null
                    || type.getValue() == null || payment.getValue() == null || name.isBlank()) {
                view.text("saleFeedback", "Choose an eligible confirmed event, ticket type and payment method, then enter a buyer name.");
            } else if (!amount.matches("[0-9]{1,10}(\\.[0-9]{1,2})?")) {
                view.text("saleFeedback", "Enter a non-negative ticket price with up to two decimal places.");
            } else if (!workspace.validPhone(number)) {
                view.text("saleFeedback", "Enter a phone number with 7 to 15 digits.");
            } else if (workspace.eventTickets(selected).size() >= venue.capacity()) {
                view.text("saleFeedback", "This event is sold out.");
            } else {
                try {
                    Ticket ticket = workspace.data.sellTicket(selected, workspace.employeeKey, name, number,
                            type.getValue(), new BigDecimal(amount), payment.getValue(), LocalDateTime.now());
                    clear.run();
                    view.text("saleFeedback", "Ticket sold. Barcode: " + ticket.barcode());
                } catch (IllegalArgumentException error) {
                    view.text("saleFeedback", error.getMessage());
                    return;
                }
                view.feedback("saleFeedback", true);
                details.run();
            }
        });
        return () -> {
            workspace.selectEvents(event, workspace.upcoming());
            details.run();
        };
    }

}
