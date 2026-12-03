package org.example.event;

import javafx.animation.PauseTransition;
import javafx.application.Application;
import org.example.event.util.Navigation;
import javafx.fxml.FXMLLoader;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.stage.Screen;
import javafx.stage.Stage;
import javafx.util.Duration;

import java.io.IOException;

public class AuraEventsApplication extends Application {
    private static final double WIDTH = 1300;
    private static final double HEIGHT = 600;

    @Override
    public void start(Stage stage) throws IOException {
        Parent splash = FXMLLoader.load(Navigation.resource("shared/Logo.fxml"));
        Parent login = new Navigation().loadLogin();
        Scene scene = new Scene(splash, WIDTH, HEIGHT);
        stage.setTitle("Event Management");
        stage.setScene(scene);
        var available = Screen.getPrimary().getVisualBounds();
        if (available.getWidth() < WIDTH) {
            stage.setWidth(available.getWidth());
        }
        if (available.getHeight() < HEIGHT) {
            stage.setHeight(available.getHeight());
        }
        stage.show();

        PauseTransition delay = new PauseTransition(Duration.seconds(3));
        delay.setOnFinished(event -> {
            if (stage.isShowing()) {
                scene.setRoot(login);
            }
        });
        delay.play();
    }

    public static void main(String[] args) {
        launch();
    }
}
