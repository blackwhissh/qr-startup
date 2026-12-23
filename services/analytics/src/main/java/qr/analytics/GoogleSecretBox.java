package qr.analytics;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** QR-63: refresh and access tokens stay encrypted at rest. */
@Component
public class GoogleSecretBox {
  private final SecretKeySpec key;
  private final SecureRandom random = new SecureRandom();

  public GoogleSecretBox(@Value("${karte.google.key:local-google-key}") String secret) {
    try {
      byte[] digest = MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
      this.key = new SecretKeySpec(digest, "AES");
    } catch (Exception error) {
      throw new IllegalStateException("Google credential key could not be prepared.");
    }
  }

  public String seal(String plain) {
    try {
      byte[] iv = new byte[12];
      random.nextBytes(iv);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, iv));
      byte[] encrypted = cipher.doFinal(plain.getBytes(StandardCharsets.UTF_8));
      ByteBuffer packed = ByteBuffer.allocate(iv.length + encrypted.length);
      packed.put(iv).put(encrypted);
      return Base64.getEncoder().encodeToString(packed.array());
    } catch (Exception error) {
      throw new IllegalStateException("Google credential could not be stored.");
    }
  }

  public String open(String sealed) {
    try {
      byte[] packed = Base64.getDecoder().decode(sealed);
      byte[] iv = new byte[12];
      System.arraycopy(packed, 0, iv, 0, 12);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, iv));
      return new String(cipher.doFinal(packed, 12, packed.length - 12), StandardCharsets.UTF_8);
    } catch (Exception error) {
      throw new IllegalStateException("Google credential could not be read.");
    }
  }
}
