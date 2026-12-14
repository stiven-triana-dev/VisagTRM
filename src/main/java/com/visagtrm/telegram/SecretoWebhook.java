package com.visagtrm.telegram;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class SecretoWebhook {

    private SecretoWebhook() {
    }

    public static String paraTelegram(String secreto) {
        if (secreto == null || secreto.isBlank()) {
            return "";
        }
        try {
            byte[] huella = MessageDigest.getInstance("SHA-256").digest(secreto.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(huella);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La JVM no tiene SHA-256", e);
        }
    }
}
