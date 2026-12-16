module org.example.event {
    requires javafx.controls;
    requires javafx.fxml;
    requires java.logging;
    requires java.desktop;
    requires com.google.zxing;
    requires net.sf.jasperreports.core;
    requires net.sf.jasperreports.jdt;
    requires net.sf.jasperreports.fonts;
    requires net.sf.jasperreports.pdf;
    requires net.sf.jasperreports.pdf.classic;
    // JasperReports loads these modules through its JRXML and exporter extensions.
    requires org.apache.commons.beanutils2;
    requires org.apache.commons.collections4;
    requires com.fasterxml.jackson.dataformat.xml;
    requires com.ctc.wstx;
    requires java.sql;
    requires org.postgresql.jdbc;

    opens org.example.event.controller.shared to javafx.fxml;
    opens org.example.event.controller.manager to javafx.fxml;
    opens org.example.event.controller.employee to javafx.fxml;
    opens org.example.event.controller.organizer to javafx.fxml;
    opens org.example.event.controller.accountant to javafx.fxml;
    exports org.example.event;
}
