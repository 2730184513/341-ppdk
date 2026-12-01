package edu.usm.ppdk.infrastructure.adapter.port;

import edu.usm.ppdk.domain.identity.adapter.port.ICredentialPort;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

public final class CredentialPort implements ICredentialPort {
    private final SecureRandom random = new SecureRandom();

    public String generate() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public String hash(String credential) {
        if (credential == null || !credential.matches("[A-Za-z0-9_-]{43}")) return null;
        try {
            byte[] raw = Base64.getUrlDecoder().decode(credential);
            if (raw.length != 32 || !Base64.getUrlEncoder().withoutPadding().encodeToString(raw).equals(credential)) return null;
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(raw));
        } catch (IllegalArgumentException invalid) {
            return null;
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 is unavailable", impossible);
        }
    }

    public boolean constantTimeMatches(String supplied, String expected) {
        if (supplied == null || expected == null || supplied.length() > 128) return false;
        return MessageDigest.isEqual(supplied.getBytes(StandardCharsets.UTF_8), expected.getBytes(StandardCharsets.UTF_8));
    }
}
