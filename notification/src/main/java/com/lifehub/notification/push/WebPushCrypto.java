package com.lifehub.notification.push;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.SecureRandom;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * Message encryption for Web Push (RFC 8291) with the aes128gcm content coding (RFC 8188), using only the JDK. The
 * whole payload is one record, so it must fit in {@link #MAX_PAYLOAD} bytes.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class WebPushCrypto {

    /** Record size advertised in the header. */
    static final int RECORD_SIZE = 4096;

    /** The most plaintext one record holds: the record size less the delimiter and the GCM tag. */
    public static final int MAX_PAYLOAD = RECORD_SIZE - 1 - 16;

    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Encrypts {@code payload} for a browser, given its public key (p256dh) and auth secret, with a fresh key pair
     * and salt. Returns the request body: header (salt, record size, sender key) followed by the ciphertext.
     */
    public static byte[] encrypt(byte[] payload, byte[] uaPublic, byte[] authSecret) {
        byte[] salt = new byte[16];
        RANDOM.nextBytes(salt);
        return encrypt(payload, uaPublic, authSecret, EcKeys.generate(), salt);
    }

    /** As {@link #encrypt(byte[], byte[], byte[])}, with the sender key pair and salt given (for tests). */
    static byte[] encrypt(byte[] payload, byte[] uaPublic, byte[] authSecret, KeyPair sender, byte[] salt) {
        if (payload.length > MAX_PAYLOAD) {
            throw new IllegalArgumentException("Push payload too large: " + payload.length + " bytes");
        }
        try {
            byte[] asPublic = EcKeys.encode((ECPublicKey) sender.getPublic());
            byte[] ecdhSecret = ecdh((ECPrivateKey) sender.getPrivate(), EcKeys.publicKey(uaPublic));
            byte[][] keyAndNonce = keyAndNonce(ecdhSecret, authSecret, uaPublic, asPublic, salt);

            byte[] plaintext = Arrays.copyOf(payload, payload.length + 1);
            plaintext[payload.length] = 0x02; // last-record delimiter, no padding
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(keyAndNonce[0], "AES"),
                    new GCMParameterSpec(128, keyAndNonce[1]));
            byte[] ciphertext = cipher.doFinal(plaintext);

            return ByteBuffer.allocate(16 + 4 + 1 + asPublic.length + ciphertext.length)
                    .put(salt).putInt(RECORD_SIZE).put((byte) asPublic.length).put(asPublic).put(ciphertext)
                    .array();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Web Push encryption failed", ex);
        }
    }

    /**
     * The content-encryption key (16 bytes) and nonce (12 bytes), derived as RFC 8291 section 3.4 describes. Both
     * sides of the exchange derive the same values, so this also serves decryption in tests.
     */
    static byte[][] keyAndNonce(byte[] ecdhSecret, byte[] authSecret, byte[] uaPublic, byte[] asPublic, byte[] salt)
            throws GeneralSecurityException {
        byte[] prkKey = hmac(authSecret, ecdhSecret);
        byte[] keyInfo = concat("WebPush: info\0".getBytes(StandardCharsets.US_ASCII), uaPublic, asPublic, new byte[] { 1 });
        byte[] ikm = hmac(prkKey, keyInfo);
        byte[] prk = hmac(salt, ikm);
        byte[] cek = Arrays.copyOf(hmac(prk, "Content-Encoding: aes128gcm\0\1".getBytes(StandardCharsets.US_ASCII)), 16);
        byte[] nonce = Arrays.copyOf(hmac(prk, "Content-Encoding: nonce\0\1".getBytes(StandardCharsets.US_ASCII)), 12);
        return new byte[][] { cek, nonce };
    }

    /** The shared ECDH secret of a private and a public key. */
    static byte[] ecdh(ECPrivateKey privateKey, ECPublicKey publicKey) throws GeneralSecurityException {
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(privateKey);
        agreement.doPhase(publicKey, true);
        return agreement.generateSecret();
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] concat(byte[]... parts) {
        int length = 0;
        for (byte[] part : parts) {
            length += part.length;
        }
        ByteBuffer buffer = ByteBuffer.allocate(length);
        for (byte[] part : parts) {
            buffer.put(part);
        }
        return buffer.array();
    }
}
