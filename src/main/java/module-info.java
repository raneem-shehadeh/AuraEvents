module org.example.event {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.logging;
    requires java.sql;
    requires org.postgresql.jdbc;

    opens org.example.event.controller.shared to javafx.fxml;
    opens org.example.event.controller.manager to javafx.fxml;
    opens org.example.event.controller.employee to javafx.fxml;
    opens org.example.event.controller.organizer to javafx.fxml;
    opens org.example.event.controller.accountant to javafx.fxml;
    exports org.example.event;
}
