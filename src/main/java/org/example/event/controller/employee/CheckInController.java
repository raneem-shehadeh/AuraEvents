package org.example.event.controller.employee;

import org.example.event.controller.shared.EventDialogs;

import javafx.scene.control.Button;
import javafx.scene.control.TextField;

import java.time.LocalDateTime;

import org.example.event.model.Ticket;
import org.example.event.model.Event;

import org.example.event.controller.employee.EmployeeWorkspace.View;

public final class CheckInController {
    private EmployeeWorkspace workspace;

    Runnable configure(EmployeeWorkspace workspace, View view) {
        this.workspace = workspace;
        return configure(view);
    }

    private Runnable configure(View view) {
        TextField barcode = view.get("barcode");
        Button confirm = view.button("confirmButton");
        Runnable search = () -> {
            Ticket ticket = workspace.findTicket(barcode.getText());
            Event event = ticket == null ? null : workspace.assignments().stream()
                    .filter(candidate -> candidate.key().equals(ticket.eventKey()) && !candidate.status().equals("Cancelled"))
                    .findFirst().orElse(null);
            boolean found = event != null;
            view.text("scanResult", found ? ticket.checkedAt() == null ? "Valid Ticket" : "Already Checked In"
                    : barcode.getText().isBlank() ? "Ready to scan" : "No eligible ticket found");
            view.text("ticketBarcodeLabel", found ? ticket.barcode() : "—");
            view.text("eventTitleLabel", found ? event.name() : "—");
            view.text("buyerNameLabel", found ? ticket.buyer() : "—");
            view.text("ticketTypeLabel", found ? ticket.type() : "—");
            view.text("eventDateLabel", found ? EventDialogs.DATE.format(event.date()) : "—");
            view.text("eventTimeLabel", workspace.eventTime(event));
            view.text("venueLabel", found && !event.venue().isBlank() ? event.venue() : "—");
            view.text("checkInStatusLabel", found ? ticket.checkedAt() == null ? "Not Yet" : "Checked In" : "—");
            view.text("checkInTimeLabel", found && ticket.checkedAt() != null ? workspace.TIME.format(ticket.checkedAt()) : "—");
            confirm.setDisable(!found || ticket.checkedAt() != null);
        };
        barcode.clear();
        barcode.textProperty().addListener((observable, old, value) -> confirm.setDisable(true));
        barcode.setOnAction(action -> search.run());
        view.button("searchButton").setOnAction(action -> search.run());
        confirm.setOnAction(action -> {
            Ticket ticket = workspace.findTicket(barcode.getText());
            if (ticket != null && ticket.checkedAt() == null && workspace.assignments().stream()
                    .anyMatch(event -> ticket.eventKey().equals(event.key()) && !event.status().equals("Cancelled"))) {
                workspace.data.tickets.set(workspace.data.tickets.indexOf(ticket), ticket.checkIn(workspace.employeeKey, LocalDateTime.now()));
            }
            search.run();
        });
        return search;
    }

}
