package org.example.event.util;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import net.sf.jasperreports.engine.JREmptyDataSource;
import net.sf.jasperreports.engine.JRException;
import net.sf.jasperreports.engine.JasperCompileManager;
import net.sf.jasperreports.engine.JasperFillManager;
import net.sf.jasperreports.engine.JasperPrint;
import org.example.event.dao.TicketDAO;
import org.example.event.model.User;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ElectronicTickets {
    private static final Logger LOGGER = Logger.getLogger(ElectronicTickets.class.getName());
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM uuuu", Locale.ENGLISH);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm", Locale.ENGLISH);
    private final TicketDAO tickets = new TicketDAO();

    public record Document(String status, String filename, JasperPrint report) {}

    public Document generate(User employee, int ticketId) throws SQLException, IOException {
        var data = tickets.ownTicketDetails(employee, ticketId);
        String code = data.barcode();
        String status = data.checkedAt() != null ? "Already checked in" : data.admissionStatus();
        if (data.checkedAt() != null && !"Confirmed".equals(data.admissionStatus())) {
            status += " · " + data.admissionStatus();
        }
        try (var source = ElectronicTickets.class.getResourceAsStream("/reports/ElectronicTicket.jrxml")) {
            if (source == null) throw new IllegalArgumentException("The electronic ticket template is unavailable.");
            var report = JasperCompileManager.compileReport(source);
            var filled = JasperFillManager.fillReport(report, new HashMap<>(Map.ofEntries(
                    Map.entry("REPORT_LOGO", Navigation.resource("images/signin-images/aura-logo.png")),
                    Map.entry("QR", qrImage(code)),
                    Map.entry("EVENT", data.event()),
                    Map.entry("SCHEDULE", DATE.format(data.date()) + "  ·  "
                            + TIME.format(data.start()) + " – " + TIME.format(data.end())),
                    Map.entry("VENUE", data.venue()),
                    Map.entry("ADDRESS", data.address() == null ? "" : data.address()),
                    Map.entry("HOLDER", data.buyer()),
                    Map.entry("TYPE", data.type()),
                    Map.entry("PAYMENT", Money.format(data.price()) + "  ·  " + data.payment()),
                    Map.entry("PURCHASE", "Purchased " + DATE.format(data.soldAt()) + " at " + TIME.format(data.soldAt())),
                    Map.entry("BARCODE", code),
                    Map.entry("STATUS", status)
            )), new JREmptyDataSource(1));
            return new Document(status, "AuraEvents-Ticket-" + code.replaceAll("[^A-Za-z0-9_-]", "_") + ".pdf", filled);
        } catch (JRException | WriterException failure) {
            LOGGER.log(Level.WARNING, "Could not render the electronic ticket document", failure);
            throw new IllegalArgumentException("The electronic ticket could not be generated.", failure);
        }
    }

    public static BufferedImage qrImage(String code) throws WriterException {
        var matrix = new QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 468, 468,
                Map.of(EncodeHintType.MARGIN, 4, EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M));
        var image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_BYTE_BINARY);
        for (int y = 0; y < matrix.getHeight(); ++y) {
            for (int x = 0; x < matrix.getWidth(); ++x) {
                image.setRGB(x, y, matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
            }
        }
        return image;
    }
}
