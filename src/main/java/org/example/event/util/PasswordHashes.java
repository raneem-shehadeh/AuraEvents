package org.example.event.util;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.HexFormat;

public final class PasswordHashes {
    private static final int ITERATIONS = 600_000;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final HexFormat HEX = HexFormat.of();

    private PasswordHashes() {}

    public static String hash(String password) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return "pbkdf2-sha256:" + ITERATIONS + ":" + HEX.formatHex(salt) + ":" + HEX.formatHex(derive(password, salt));
    }

    public static boolean verify(String password, String stored) {
        String[] fields = stored.split(":");
        return fields.length == 4 && fields[0].equals("pbkdf2-sha256") && fields[1].equals(Integer.toString(ITERATIONS))
                && MessageDigest.isEqual(HEX.parseHex(fields[3]), derive(password, HEX.parseHex(fields[2])));
    }

    private static byte[] derive(String password, byte[] salt) {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException failure) {
            throw new IllegalStateException("PBKDF2 unavailable", failure);
        } finally {
            spec.clearPassword();
        }
    }
}
