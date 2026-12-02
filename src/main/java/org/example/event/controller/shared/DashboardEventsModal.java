package org.example.event.controller.shared;

import org.example.event.util.Navigation;

import javafx.geometry.Pos;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;
import javafx.stage.Window;

public final class DashboardEventsModal {
    public static void show(Window owner, String heading, TableView<?> table, double width) {
        Stage modal = new Stage();
        modal.initOwner(owner);
        modal.initModality(Modality.WINDOW_MODAL);
        modal.setTitle(heading);
        modal.setResizable(false);
        VBox.setVgrow(table, Priority.ALWAYS);

        Label title = new Label(heading);
        title.getStyleClass().add("events-modal-title");
        Button close = new Button("Close");
        close.getStyleClass().add("events-modal-close");
        close.setCancelButton(true);
        close.setOnAction(event -> modal.close());
        HBox footer = new HBox(close);
        footer.setAlignment(Pos.CENTER_RIGHT);

        VBox content = new VBox(title, table, footer);
        content.getStyleClass().add("events-modal");
        Scene scene = new Scene(content, width, 365);
        scene.getStylesheets().add(Navigation.resource("css/aura-events.css").toExternalForm());
        modal.setScene(scene);
        modal.setOnShown(event -> {
            modal.setX(owner.getX() + (owner.getWidth() - modal.getWidth()) / 2);
            modal.setY(owner.getY() + (owner.getHeight() - modal.getHeight()) / 2);
        });
        modal.show();
    }
}
