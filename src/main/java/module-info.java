module org.example.event {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.logging;

    opens org.example.event.controller.shared to javafx.fxml;
    opens org.example.event.controller.manager to javafx.fxml;
    opens org.example.event.controller.employee to javafx.fxml;
    exports org.example.event;
}
