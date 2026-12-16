package org.example.event.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;

public final class PasswordHashes {
    private static final int ITERATIONS = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private PasswordHashes() {}

    public static String hash(String password) {
        char[] characters = password.toCharArray();
        try {
            return hash(characters);
        } finally {
            Arrays.fill(characters, '\0');
        }
    }

    public static String hash(char[] password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return "pbkdf2-sha256:" + ITERATIONS + ":" + HEX.formatHex(salt) + ":" + HEX.formatHex(derive(password, salt));
    }

    public static boolean verify(String password, String stored) {
        if (password == null || stored == null) return false;
        String[] fields = stored.split(":");
        return fields.length == 4 && fields[0].equals("pbkdf2-sha256") && fields[1].equals(Integer.toString(ITERATIONS))
                && fields[2].matches("[0-9a-fA-F]{32}") && fields[3].matches("[0-9a-fA-F]{64}")
                && matches(password, fields);
    }

    private static boolean matches(String password, String[] fields) {
        char[] characters = password.toCharArray();
        try {
            return MessageDigest.isEqual(HEX.parseHex(fields[3]), derive(characters, HEX.parseHex(fields[2])));
        } finally {
            Arrays.fill(characters, '\0');
        }
    }

    private static byte[] derive(char[] password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("PBKDF2 unavailable", failure);
        } finally {
            spec.clearPassword();
        }
    }
}
