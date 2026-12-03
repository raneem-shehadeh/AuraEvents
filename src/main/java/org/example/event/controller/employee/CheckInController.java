package org.example.event.controller.employee;

import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.StatusBadgeCell;
import javafx.css.PseudoClass;
import javafx.scene.control.Label;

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
            Event event = ticket == null ? null : workspace.data.events.stream()
                    .filter(candidate -> candidate.key().equals(ticket.eventKey()) && org.example.event.util.ApplicationData.canCheckIn(candidate, LocalDateTime.now()))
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
            view.text("venueLabel", found ? workspace.data.planning.venueName(event) : "—");
            Label status = view.get("checkInStatusLabel");
            StatusBadgeCell.styleBadge(status,
                    found ? ticket.checkedAt() == null ? "Not Yet" : "Checked In" : "—");
            status.getStyleClass().add("internal-standalone-status");
            Label scanResult = view.get("scanResult");
            scanResult.getParent().pseudoClassStateChanged(PseudoClass.getPseudoClass("verified"), found);
            scanResult.getParent().pseudoClassStateChanged(PseudoClass.getPseudoClass("rejected"),
                    !found && !barcode.getText().isBlank());
            view.text("checkInTimeLabel", found && ticket.checkedAt() != null ? workspace.TIME.format(ticket.checkedAt()) : "—");
            confirm.setDisable(!found || ticket.checkedAt() != null || ticket.soldAt().isAfter(LocalDateTime.now()));
        };
        barcode.clear();
        barcode.textProperty().addListener((observable, old, value) -> confirm.setDisable(true));
        barcode.setOnAction(action -> search.run());
        view.button("searchButton").setOnAction(action -> search.run());
        confirm.setOnAction(action -> {
            Ticket ticket = workspace.findTicket(barcode.getText());
            workspace.data.checkIn(ticket, workspace.employeeKey, LocalDateTime.now());
            search.run();
        });
        return search;
    }

}
