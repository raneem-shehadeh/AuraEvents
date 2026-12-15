package org.example.event.util;

import java.security.SecureRandom;
import java.util.HexFormat;

public final class TicketBarcodes {
    private static final SecureRandom RANDOM = new SecureRandom();

    private TicketBarcodes() {}

    public static String generate() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return SchemaValidation.barcode("AUR-" + HexFormat.of().formatHex(bytes));
    }
}
