package com.zenvia.rental.user.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Cipher;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;

@Component
public class LicenceProtection {
    private final SecretKeySpec key;

    public LicenceProtection(@Value("${LICENCE_ENCRYPTION_KEY:}") String encoded) {
        if (encoded.isBlank()) {
            key = null;
            return;
        }
        byte[] bytes = Base64.getDecoder().decode(encoded);
        if (bytes.length != 32) throw new IllegalArgumentException("Expected a 32-byte licence key");
        key = new SecretKeySpec(bytes, "AES");
    }

    public boolean configured() { return key != null; }

    public String encrypt(Long userId, String licence) {
        if (!configured()) throw new IllegalStateException("Missing licence encryption key");
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key);
            cipher.updateAAD(userId.toString().getBytes(StandardCharsets.UTF_8));
            byte[] encrypted = cipher.doFinal(licence.getBytes(StandardCharsets.UTF_8));
            byte[] iv = cipher.getIV();
            return Base64.getEncoder().encodeToString(ByteBuffer.allocate(iv.length + encrypted.length)
                    .put(iv).put(encrypted).array());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not protect licence", e);
        }
    }
}
