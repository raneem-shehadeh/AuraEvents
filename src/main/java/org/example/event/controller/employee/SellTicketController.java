package org.example.event.controller.employee;

import org.example.event.controller.employee.EmployeeWorkspace.View;
import org.example.event.controller.shared.EventDialogs;
import org.example.event.controller.shared.StatusBadgeCell;
import org.example.event.dao.TicketDAO;
import org.example.event.model.Ticket;
import org.example.event.model.User;
import org.example.event.util.SchemaValidation;

import javafx.scene.Node;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;

import java.sql.SQLException;
import java.util.List;

public final class SellTicketController {
    private final TicketDAO dao = new TicketDAO();
    private int request;

    private record Outcome(Ticket confirmed, Ticket unresolved) {}

    Runnable configure(EmployeeWorkspace workspace, View view) {
        ComboBox<TicketDAO.SaleEvent> event = view.get("saleEvent");
        ComboBox<String> type = view.get("ticketType"), payment = view.get("payment");
        TextField price = view.get("price"), buyer = view.get("buyer"), phone = view.get("phone");
        var sell = view.button("issueTicket");
        var clearButton = view.button("clearButton");
        List<Node> inputs = List.of(event, type, payment, price, buyer, phone, clearButton);
        var navigation = workspace.navigationContext;
        SchemaValidation.restrictMoney(price);
        SchemaValidation.limitText(buyer, 100);
        SchemaValidation.restrictPhone(phone);

        Runnable details = () -> {
            var selected = event.getValue();
            view.text("selectedEventTitle", selected == null ? "Select an event" : selected.title());
            view.text("eventDate", selected == null ? "—" : EventDialogs.DATE.format(selected.date()));
            view.text("eventVenue", selected == null ? "—" : selected.venue());
            view.text("eventTime", selected == null ? "—" : selected.start() + " – " + selected.end());
            view.text("eventCapacity", selected == null ? "—" : selected.capacity());
            view.text("eventSold", selected == null ? "—" : selected.sold());
            view.text("eventRemaining", selected == null ? "—" : selected.capacity() - selected.sold());
            Label status = view.get("eventStatus");
            StatusBadgeCell.styleBadge(status, selected == null ? "—" : selected.status());
            if (!status.getStyleClass().contains("internal-standalone-status")) {
                status.getStyleClass().add("internal-standalone-status");
            }
        };
        event.valueProperty().addListener((observable, old, selected) -> details.run());
        type.valueProperty().addListener((observable, old, selected) -> price.setText(switch (selected == null ? "" : selected) {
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
        Runnable controls = () -> {
            var pending = navigation.pendingSale(workspace.employeeKey);
            inputs.forEach(input -> input.setDisable(pending != null));
            sell.setText(pending == null ? "Sell Ticket" : "Check Sale Outcome");
            if (pending != null) {
                view.feedback("saleFeedback", false);
                view.text("saleFeedback", "Sale unconfirmed. Check the outcome for barcode " + pending.barcode()
                        + " before submitting another sale.");
            }
        };
        clearButton.setOnAction(action -> {
            clear.run();
            event.setValue(null);
        });

        Runnable reload = () -> {
            int token = ++request;
            var actor = navigation.currentUser();
            navigation.manage(workspace.scene, () -> dao.listSaleEvents(actor), rows -> {
                if (token != request) return;
                var previous = event.getValue();
                event.getItems().setAll(rows);
                event.setValue(previous == null ? null : rows.stream()
                        .filter(row -> row.id() == previous.id()).findFirst().orElse(null));
                details.run();
            }, error -> {
                if (token != request) return;
                event.getItems().clear();
                event.setValue(null);
                details.run();
                controls.run();
                if (navigation.pendingSale(workspace.employeeKey) == null) {
                    Label feedback = view.get("saleFeedback");
                    String previous = feedback.getText();
                    if (previous != null && previous.startsWith("Ticket sold. Barcode: ")) {
                        view.text("saleFeedback", previous.lines().findFirst().orElse(previous)
                                + "\nAvailability could not be refreshed.");
                    } else {
                        view.feedback("saleFeedback", false);
                        view.text("saleFeedback", error);
                    }
                }
            });
        };

        sell.setOnAction(action -> {
            if (sell.isDisabled()) return;
            var pending = navigation.pendingSale(workspace.employeeKey);
            var actor = navigation.currentUser();
            TicketDAO.Draft draft = null;
            try {
                if (pending == null) {
                    var selected = event.getValue();
                    if (selected == null) throw new IllegalArgumentException("Choose an eligible confirmed event.");
                    draft = new TicketDAO.Draft(selected.id(), buyer.getText(), phone.getText(), type.getValue(),
                            SchemaValidation.money(price.getText()), payment.getValue());
                }
            } catch (IllegalArgumentException failure) {
                view.feedback("saleFeedback", false);
                view.text("saleFeedback", failure.getMessage());
                return;
            }
            TicketDAO.Draft submitted = draft;
            sell.setDisable(true);
            inputs.forEach(input -> input.setDisable(true));
            workspace.setTicketWritePending(true);
            ++request;
            navigation.manage(workspace.scene, () -> {
                if (pending != null) return reconcile(actor, pending);
                try {
                    return new Outcome(dao.sell(actor, submitted), null);
                } catch (TicketDAO.UncertainSale unknown) {
                    navigation.rememberPendingSale(unknown.attempted());
                    return reconcile(actor, unknown.attempted());
                }
            }, result -> {
                workspace.setTicketWritePending(false);
                sell.setDisable(false);
                if (result.confirmed() != null) {
                    if (pending != null || result.unresolved() != null) {
                        navigation.resolvePendingSale(pending != null ? pending : result.unresolved());
                    }
                    clear.run();
                    view.feedback("saleFeedback", true);
                    view.text("saleFeedback", "Ticket sold. Barcode: " + result.confirmed().barcode());
                }
                controls.run();
                reload.run();
                if (result.confirmed() != null && workspace.showing(view)) {
                    TicketDocuments.saleSaved(workspace, result.confirmed(), event::requestFocus);
                }
            }, error -> {
                workspace.setTicketWritePending(false);
                sell.setDisable(false);
                controls.run();
                if (navigation.pendingSale(workspace.employeeKey) == null) {
                    view.feedback("saleFeedback", false);
                    view.text("saleFeedback", error);
                }
                if (navigation.currentUser() != null) reload.run();
            });
        });

        return () -> {
            controls.run();
            details.run();
            reload.run();
        };
    }

    private Outcome reconcile(User actor, Ticket attempted) {
        try {
            return new Outcome(dao.reconcile(actor, attempted), attempted);
        } catch (SQLException unavailable) {
            return new Outcome(null, attempted);
        }
    }
}
