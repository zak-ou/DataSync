package com.datasync.security.credential;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.UUID;

public final class CredentialSecret {
    private static final SecureRandom RANDOM = new SecureRandom();

    private CredentialSecret() {}

    public static byte[] generate() {
        byte[] value = new byte[32];
        RANDOM.nextBytes(value);
        return value;
    }

    public static byte[] hash(byte[] secret) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(secret);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static String encode(byte[] secret) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(secret);
    }

    public static String token(String prefix, UUID id, byte[] secret) {
        return prefix + id + "." + encode(secret);
    }
}
