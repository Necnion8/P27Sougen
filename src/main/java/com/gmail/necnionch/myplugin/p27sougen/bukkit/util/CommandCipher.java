package com.gmail.necnionch.myplugin.p27sougen.bukkit.util;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;

public final class CommandCipher {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int KEY_SIZE = 256;
    private static final int NONCE_SIZE = 12;
    private static final int TAG_SIZE = 128;

    private static final SecureRandom RANDOM = new SecureRandom();

    private CommandCipher() {}

    public static SecretKey generateServerKey() throws IllegalStateException {
        try {
            KeyGenerator generator = KeyGenerator.getInstance("AES");
            generator.init(KEY_SIZE, RANDOM);
            return generator.generateKey();

        } catch (Exception e) {
            throw new IllegalStateException("Failed to generate server key.", e);
        }
    }

    /**
     * @return Base64(nonce + ciphertext + authentication tag)
     */
    public static String encode(String command, SecretKey key) throws IllegalStateException {
        try {
            byte[] nonce = new byte[NONCE_SIZE];
            RANDOM.nextBytes(nonce);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_SIZE, nonce));

            byte[] encrypted = cipher.doFinal(command.getBytes(StandardCharsets.UTF_8));
            byte[] result = new byte[nonce.length + encrypted.length];

            System.arraycopy(nonce, 0, result, 0, nonce.length);
            System.arraycopy(encrypted, 0, result, nonce.length, encrypted.length);

            return Base64.getEncoder().encodeToString(result);

        } catch (Exception e) {
            throw new IllegalStateException("Failed to encrypt command.", e);
        }
    }

    public static String decode(String encoded, SecretKey key) throws IllegalArgumentException {
        try {
            byte[] data = Base64.getDecoder().decode(encoded);

            if (data.length < NONCE_SIZE + TAG_SIZE / 8) {
                throw new IllegalArgumentException("Invalid encrypted data.");
            }

            byte[] nonce = new byte[NONCE_SIZE];
            byte[] encrypted = new byte[data.length - NONCE_SIZE];

            System.arraycopy(data, 0, nonce, 0, NONCE_SIZE);
            System.arraycopy(data, NONCE_SIZE, encrypted, 0, encrypted.length);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_SIZE, nonce));

            byte[] decrypted = cipher.doFinal(encrypted);
            return new String(decrypted, StandardCharsets.UTF_8);

        } catch (Exception e) {
            throw new IllegalArgumentException("Command authentication or decryption failed.", e);
        }
    }

    /**
     * Base64 形式の秘密鍵を読み込む。
     */
    public static SecretKey loadServerKey(String encodedKey) throws IllegalArgumentException {
        byte[] keyBytes = Base64.getDecoder().decode(encodedKey);

        if (keyBytes.length != KEY_SIZE / 8) {
            throw new IllegalArgumentException("Invalid AES-256 key.");
        }

        return new SecretKeySpec(keyBytes, "AES");
    }

    /**
     * 秘密鍵を Base64 形式に変換する。
     */
    public static String saveServerKey(SecretKey key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }
}