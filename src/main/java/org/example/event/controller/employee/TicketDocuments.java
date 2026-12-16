package org.example.event.controller.employee;

import javafx.application.Platform;
import javafx.event.ActionEvent;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.layout.VBox;
import javafx.stage.Window;
import org.example.event.controller.shared.ManagementDialogs;
import org.example.event.controller.shared.ReportPreview;
import org.example.event.model.Ticket;
import org.example.event.util.ElectronicTickets;

final class TicketDocuments {
    private TicketDocuments() {}

    static void show(Window owner, ElectronicTickets.Document document) {
        ReportPreview.show(owner, "Electronic Ticket · " + document.status(), document.report(), document.filename());
    }

    static void saleSaved(EmployeeWorkspace workspace, Ticket ticket, Runnable nextSale) {
        var view = new ButtonType("View Ticket", ButtonBar.ButtonData.OTHER);
        var export = new ButtonType("Export PDF", ButtonBar.ButtonData.OTHER);
        var print = new ButtonType("Print Ticket", ButtonBar.ButtonData.OTHER);
        var again = new ButtonType("Sell Another Ticket", ButtonBar.ButtonData.OK_DONE);
        Dialog<ButtonType> dialog = ManagementDialogs.open(workspace.scene.getWindow(), "Ticket sold",
                view, export, print, again, ButtonType.CLOSE);
        var pane = dialog.getDialogPane();
        pane.setPrefWidth(748);
        var another = (javafx.scene.layout.Region) pane.lookupButton(again);
        ButtonBar.setButtonUniformSize(another, false);
        another.setMinWidth(145);
        var code = new Label(ticket.barcode());
        code.getStyleClass().add("dashboard-section-title");
        var feedback = new Label();
        feedback.setWrapText(true);
        pane.setContent(new VBox(8, new Label("The sale was saved successfully."), code, feedback));

        var navigation = workspace.navigationContext;
        var employee = navigation.currentUser();
        var generator = new ElectronicTickets();
        class Actions {
            private ElectronicTickets.Document document;

            void busy(boolean busy) {
                pane.lookupButton(view).setDisable(busy);
                pane.lookupButton(export).setDisable(busy || document == null);
                pane.lookupButton(print).setDisable(busy || document == null);
            }

            void generate(boolean preview) {
                busy(true);
                feedback.setText("Preparing the electronic ticket…");
                navigation.manage(workspace.scene, () -> generator.generate(employee, ticket.ticketId()), result -> {
                    document = result;
                    busy(false);
                    feedback.setText("Electronic ticket ready.");
                    if (preview && dialog.isShowing()) show(pane.getScene().getWindow(), result);
                }, error -> {
                    busy(false);
                    feedback.setText("The sale was saved, but the ticket document could not be generated. "
                            + "Select View Ticket to retry, or reopen it from My Sales.");
                    if (navigation.currentUser() == null) dialog.close();
                });
            }
        }
        var actions = new Actions();
        pane.lookupButton(view).addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            if (actions.document == null) actions.generate(true);
            else show(pane.getScene().getWindow(), actions.document);
        });
        pane.lookupButton(export).addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            var path = ReportPreview.choosePdf(pane.getScene().getWindow(), actions.document.filename());
            if (path == null) return;
            actions.busy(true);
            navigation.manage(workspace.scene, () -> {
                ReportPreview.exportPdf(actions.document.report(), path);
                return path.getFileName();
            }, name -> {
                actions.busy(false);
                feedback.setText("Saved " + name + ".");
            }, error -> {
                actions.busy(false);
                feedback.setText("The ticket PDF could not be saved.");
            });
        });
        pane.lookupButton(print).addEventFilter(ActionEvent.ACTION, event -> {
            event.consume();
            actions.busy(true);
            navigation.manage(workspace.scene, () -> ReportPreview.print(actions.document.report()), sent -> {
                actions.busy(false);
                feedback.setText(sent ? "Ticket sent to the printer." : "Printing cancelled.");
            }, error -> {
                actions.busy(false);
                feedback.setText("The ticket could not be printed. Check your printer settings.");
            });
        });
        dialog.setOnHidden(event -> {
            if (dialog.getResult() == again) Platform.runLater(nextSale);
        });
        dialog.show();
        actions.generate(false);
    }
}
