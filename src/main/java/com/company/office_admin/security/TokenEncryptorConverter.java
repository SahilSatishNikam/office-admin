package com.company.office_admin.security;

import jakarta.annotation.PostConstruct;
import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts sensitive OAuth tokens (accessToken, refreshToken) at rest using AES-256-GCM.
 */
@Converter
@Component
public class TokenEncryptorConverter implements AttributeConverter<String, String> {

    private static final Logger log = LoggerFactory.getLogger(TokenEncryptorConverter.class);
    private static final String PREFIX = "ENC:v1:";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;

    private static volatile byte[] activeKeyBytes;

    @Value("${app.security.token-encryption-key:}")
    private String configuredKey;

    @PostConstruct
    public void init() {
        String sourceKey = configuredKey;
        if (sourceKey == null || sourceKey.isBlank()) {
            log.warn("TOKEN_ENCRYPTION_KEY is not configured! Using ephemeral fallback key for this session. Configure TOKEN_ENCRYPTION_KEY in production.");
            byte[] randomBytes = new byte[32];
            new SecureRandom().nextBytes(randomBytes);
            activeKeyBytes = randomBytes;
            return;
        }
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            activeKeyBytes = digest.digest(sourceKey.getBytes(StandardCharsets.UTF_8));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize AES-256 token encryption key", e);
        }
    }

    private byte[] resolveKeyBytes() {
        if (activeKeyBytes == null) {
            byte[] randomBytes = new byte[32];
            new SecureRandom().nextBytes(randomBytes);
            activeKeyBytes = randomBytes;
        }
        return activeKeyBytes;
    }

    @Override
    public String convertToDatabaseColumn(String rawToken) {
        if (rawToken == null || rawToken.isEmpty()) {
            return rawToken;
        }
        if (rawToken.startsWith(PREFIX)) {
            return rawToken;
        }
        try {
            byte[] iv = new byte[GCM_IV_LENGTH];
            new SecureRandom().nextBytes(iv);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            SecretKeySpec keySpec = new SecretKeySpec(resolveKeyBytes(), "AES");
            cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));

            byte[] encrypted = cipher.doFinal(rawToken.getBytes(StandardCharsets.UTF_8));
            ByteBuffer buffer = ByteBuffer.allocate(iv.length + encrypted.length);
            buffer.put(iv);
            buffer.put(encrypted);

            return PREFIX + Base64.getEncoder().encodeToString(buffer.array());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to encrypt OAuth token for persistence", e);
        }
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null || dbData.isEmpty()) {
            return dbData;
        }
        if (!dbData.startsWith(PREFIX)) {
            // Legacy plaintext token compatibility
            return dbData;
        }
        try {
            byte[] decoded = Base64.getDecoder().decode(dbData.substring(PREFIX.length()));
            ByteBuffer buffer = ByteBuffer.wrap(decoded);

            byte[] iv = new byte[GCM_IV_LENGTH];
            buffer.get(iv);
            byte[] cipherText = new byte[buffer.remaining()];
            buffer.get(cipherText);

            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            SecretKeySpec keySpec = new SecretKeySpec(resolveKeyBytes(), "AES");
            cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));

            byte[] plainBytes = cipher.doFinal(cipherText);
            return new String(plainBytes, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("Could not decrypt OAuth token (encryption key may have rotated): {}", e.getMessage());
            return null;
        }
    }
}
