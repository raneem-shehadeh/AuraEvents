package org.example.event.controller.employee;

import org.example.event.controller.employee.EmployeeWorkspace.View;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.StatusBadgeCell;
import org.example.event.dao.TicketDAO;

import javafx.css.PseudoClass;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

public final class CheckInController {
    private final TicketDAO dao = new TicketDAO();
    private TicketDAO.GateTicket result;
    private int request;

    Runnable configure(EmployeeWorkspace workspace, View view) {
        TextField barcode = view.get("barcode");
        var confirm = view.button("confirmButton");
        var lookup = view.button("searchButton");
        var navigation = workspace.navigationContext;

        Runnable display = () -> {
            var found = result;
            var ticket = found == null ? null : found.ticket();
            view.text("scanResult", ticket == null ? barcode.getText().isBlank() ? "Ready to scan" : "No eligible ticket found"
                    : ticket.isAttended() ? "Already Checked In" : found.canConfirm() ? "Valid Ticket" : "Check-in is not yet available");
            view.text("ticketBarcodeLabel", ticket == null ? "—" : ticket.barcode());
            view.text("eventTitleLabel", found == null ? "—" : found.event());
            view.text("buyerNameLabel", ticket == null ? "—" : ticket.buyer());
            view.text("ticketTypeLabel", ticket == null ? "—" : ticket.type());
            view.text("eventDateLabel", found == null ? "—" : EventDialogs.DATE.format(found.date()));
            view.text("eventTimeLabel", found == null ? "—" : found.start() + " – " + found.end());
            view.text("venueLabel", found == null ? "—" : found.venue());
            Label status = view.get("checkInStatusLabel");
            StatusBadgeCell.styleBadge(status, ticket == null ? "—" : ticket.isAttended() ? "Checked In" : "Not Yet");
            if (!status.getStyleClass().contains("internal-standalone-status")) status.getStyleClass().add("internal-standalone-status");
            Label scanResult = view.get("scanResult");
            scanResult.getParent().pseudoClassStateChanged(PseudoClass.getPseudoClass("verified"), found != null);
            scanResult.getParent().pseudoClassStateChanged(PseudoClass.getPseudoClass("rejected"),
                    found == null && !barcode.getText().isBlank());
            view.text("checkInTimeLabel", ticket != null && ticket.isAttended() ? EmployeeWorkspace.TIME.format(ticket.checkedAt()) : "—");
            confirm.setDisable(found == null || !found.canConfirm());
        };

        Runnable search = () -> {
            if (lookup.isDisabled()) return;
            int token = ++request;
            String input = barcode.getText();
            result = null;
            display.run();
            if (input.isBlank()) return;
            var actor = navigation.currentUser();
            view.text("scanResult", "Looking up ticket…");
            navigation.manage(workspace.scene, () -> dao.findForCheckIn(actor, input), found -> {
                if (token != request) return;
                result = found;
                display.run();
            }, error -> {
                if (token == request) view.text("scanResult", error);
            });
        };
        barcode.textProperty().addListener((observable, previous, value) -> {
            ++request;
            result = null;
            display.run();
        });
        barcode.setOnAction(action -> search.run());
        lookup.setOnAction(action -> search.run());
        confirm.setOnAction(action -> {
            var found = result;
            if (found == null || !found.canConfirm() || confirm.isDisabled()) return;
            var ticket = found.ticket();
            var actor = navigation.currentUser();
            confirm.setDisable(true);
            barcode.setDisable(true);
            lookup.setDisable(true);
            workspace.setTicketWritePending(true);
            ++request;
            navigation.manage(workspace.scene, () -> dao.checkIn(actor, ticket.ticketId(), ticket.eventKey(), ticket.barcode()), checked -> {
                barcode.setDisable(false);
                lookup.setDisable(false);
                workspace.setTicketWritePending(false);
                result = new TicketDAO.GateTicket(checked, found.event(), found.venue(), found.date(),
                        found.start(), found.end(), false);
                display.run();
                view.text("scanResult", "Checked In");
                barcode.requestFocus();
                barcode.selectAll();
            }, error -> {
                barcode.setDisable(false);
                lookup.setDisable(false);
                workspace.setTicketWritePending(false);
                result = null;
                display.run();
                view.text("scanResult", error);
                if (navigation.currentUser() != null && "Ticket already checked in.".equals(error)) search.run();
            });
        });
        return () -> {
            search.run();
            javafx.application.Platform.runLater(() -> {
                if (workspace.showing(view) && !barcode.isDisabled()) {
                    barcode.requestFocus();
                    barcode.selectAll();
                }
            });
        };
    }
}
