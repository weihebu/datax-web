package com.wugui.datax.admin.util;

import com.wugui.datax.admin.core.conf.JobAdminConfig;
import lombok.extern.slf4j.Slf4j;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Slf4j
public class AESUtil {

    public static final String DEFAULT_AES_KEY = "AD42F6697B035B75";
    public static final String V2_PREFIX = "v2:";

    private static final String LEGACY_PRNG = "SHA1PRNG";
    private static final String KEY_ALGORITHM = "AES";
    private static final String GCM_TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int GCM_TAG_LENGTH_BITS = 128;

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final ConcurrentMap<String, SecretKey> GCM_KEY_CACHE = new ConcurrentHashMap<>();
    private static final ConcurrentMap<String, SecretKey> LEGACY_ECB_KEY_CACHE = new ConcurrentHashMap<>();

    private static String resolveConfiguredKey() {
        JobAdminConfig config = JobAdminConfig.getAdminConfig();
        String key = config != null ? config.getDataSourceAESKey() : null;
        return (key != null && !key.isBlank()) ? key : DEFAULT_AES_KEY;
    }

    private static SecretKey getGcmSecretKey(String rawKey) {
        return GCM_KEY_CACHE.computeIfAbsent(rawKey, k -> {
            try {
                byte[] keyBytes = MessageDigest.getInstance("SHA-256")
                        .digest(k.getBytes(StandardCharsets.UTF_8));
                return new SecretKeySpec(keyBytes, KEY_ALGORITHM);
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("SHA-256 unavailable for AES-GCM key derivation", e);
            }
        });
    }

    private static SecretKey getLegacyEcbSecretKey(String rawKey) {
        return LEGACY_ECB_KEY_CACHE.computeIfAbsent(rawKey, k -> {
            try {
                KeyGenerator keygen = KeyGenerator.getInstance(KEY_ALGORITHM);
                SecureRandom secureRandom = SecureRandom.getInstance(LEGACY_PRNG);
                secureRandom.setSeed(k.getBytes(StandardCharsets.UTF_8));
                keygen.init(128, secureRandom);
                return new SecretKeySpec(keygen.generateKey().getEncoded(), KEY_ALGORITHM);
            } catch (NoSuchAlgorithmException e) {
                throw new IllegalStateException("Legacy AES key derivation failed", e);
            }
        });
    }

    /**
     * Encrypt plaintext using AES-256-GCM with a fresh random 96-bit IV (prefixed with "v2:").
     */
    public static String encrypt(String message) {
        if (message == null) {
            return null;
        }
        try {
            SecretKey key = getGcmSecretKey(resolveConfiguredKey());
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            SECURE_RANDOM.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(GCM_TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(message.getBytes(StandardCharsets.UTF_8));

            byte[] combined = new byte[iv.length + encrypted.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encrypted, 0, combined, iv.length, encrypted.length);
            return V2_PREFIX + Base64.getEncoder().encodeToString(combined);
        } catch (Exception e) {
            log.warn("content encrypt error {}", e.getMessage());
            return null;
        }
    }

    /**
     * Decrypt ciphertext transparently supporting both "v2:" AES-256-GCM and legacy AES-ECB records.
     */
    public static String decrypt(String ciphertext) {
        if (ciphertext == null) {
            return null;
        }
        try {
            String rawKey = resolveConfiguredKey();
            if (ciphertext.startsWith(V2_PREFIX)) {
                byte[] combined = Base64.getDecoder().decode(ciphertext.substring(V2_PREFIX.length()));
                if (combined.length <= GCM_IV_LENGTH_BYTES) {
                    return null;
                }
                byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
                byte[] cipherBytes = new byte[combined.length - GCM_IV_LENGTH_BYTES];
                System.arraycopy(combined, 0, iv, 0, GCM_IV_LENGTH_BYTES);
                System.arraycopy(combined, GCM_IV_LENGTH_BYTES, cipherBytes, 0, cipherBytes.length);

                Cipher cipher = Cipher.getInstance(GCM_TRANSFORMATION);
                cipher.init(Cipher.DECRYPT_MODE, getGcmSecretKey(rawKey), new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
                return new String(cipher.doFinal(cipherBytes), StandardCharsets.UTF_8);
            }

            // Legacy AES/ECB/PKCS5Padding backward compatibility for pre-existing database rows
            Cipher legacyCipher = Cipher.getInstance(KEY_ALGORITHM);
            legacyCipher.init(Cipher.DECRYPT_MODE, getLegacyEcbSecretKey(rawKey));
            return new String(legacyCipher.doFinal(Base64.getDecoder().decode(ciphertext)), StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.warn("content decrypt error {}", e.getMessage());
            return null;
        }
    }

    /**
     * Helper exposed for unit testing legacy ECB backward compatibility.
     */
    static String encryptLegacyEcbForTest(String message) {
        try {
            Cipher legacyCipher = Cipher.getInstance(KEY_ALGORITHM);
            legacyCipher.init(Cipher.ENCRYPT_MODE, getLegacyEcbSecretKey(resolveConfiguredKey()));
            return Base64.getEncoder().encodeToString(legacyCipher.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Legacy ECB test encryption failed", e);
        }
    }
}