package com.knowledgepath.api.security;

import com.knowledgepath.api.config.AppProperties;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Service;

@Service
public class CryptoService {
  private static final int IV_LENGTH = 12;
  private static final int TAG_LENGTH_BITS = 128;
  private final SecureRandom secureRandom = new SecureRandom();
  private final SecretKeySpec keySpec;

  public CryptoService(AppProperties properties) {
    this.keySpec = new SecretKeySpec(normalizeKey(requireSecret(properties.getSecurity().getEncryptionKey(), "APP_ENCRYPTION_KEY")), "AES");
  }

  public String encrypt(String plainText, String context) {
    try {
      byte[] iv = new byte[IV_LENGTH];
      secureRandom.nextBytes(iv);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, keySpec, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
      if (context != null) cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
      byte[] encrypted = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
      ByteBuffer buffer = ByteBuffer.allocate(iv.length + encrypted.length);
      buffer.put(iv);
      buffer.put(encrypted);
      return Base64.getEncoder().encodeToString(buffer.array());
    } catch (Exception exception) {
      throw new IllegalStateException("Unable to encrypt secret", exception);
    }
  }

  public String decrypt(String cipherText, String context) {
    try {
      byte[] payload = Base64.getDecoder().decode(cipherText);
      ByteBuffer buffer = ByteBuffer.wrap(payload);
      byte[] iv = new byte[IV_LENGTH];
      buffer.get(iv);
      byte[] encrypted = new byte[buffer.remaining()];
      buffer.get(encrypted);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, keySpec, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
      if (context != null) cipher.updateAAD(context.getBytes(StandardCharsets.UTF_8));
      return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
    } catch (Exception exception) {
      throw new IllegalStateException("Unable to decrypt secret", exception);
    }
  }

  private byte[] normalizeKey(String key) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
    } catch (Exception exception) {
      throw new IllegalStateException("Unable to initialize crypto key", exception);
    }
  }

  private String requireSecret(String value, String envName) {
    if (value == null || value.isBlank()) {
      throw new IllegalStateException(envName + " must be configured for this profile");
    }
    return value;
  }
}
