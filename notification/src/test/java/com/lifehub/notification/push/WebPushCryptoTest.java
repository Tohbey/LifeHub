package com.lifehub.notification.push;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.Test;

class WebPushCryptoTest {

    /** Decrypts the way a browser does (RFC 8291 from the user agent's side) and gets the payload back. */
    @Test
    void theBrowserCanDecryptWhatWeSend() throws Exception {
        KeyPair browser = EcKeys.generate();
        byte[] uaPublic = EcKeys.encode((ECPublicKey) browser.getPublic());
        byte[] auth = new byte[16];
        new java.security.SecureRandom().nextBytes(auth);
        byte[] payload = "{\"notification\":{\"title\":\"Goal reached\"}}".getBytes(StandardCharsets.UTF_8);

        byte[] body = WebPushCrypto.encrypt(payload, uaPublic, auth);

        ByteBuffer in = ByteBuffer.wrap(body);
        byte[] salt = new byte[16];
        in.get(salt);
        assertThat(in.getInt()).isEqualTo(WebPushCrypto.RECORD_SIZE);
        byte[] asPublic = new byte[in.get()];
        in.get(asPublic);
        byte[] ciphertext = new byte[in.remaining()];
        in.get(ciphertext);

        byte[] ecdh = WebPushCrypto.ecdh((ECPrivateKey) browser.getPrivate(), EcKeys.publicKey(asPublic));
        byte[][] keyAndNonce = WebPushCrypto.keyAndNonce(ecdh, auth, uaPublic, asPublic, salt);
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(keyAndNonce[0], "AES"), new GCMParameterSpec(128, keyAndNonce[1]));
        byte[] plaintext = cipher.doFinal(ciphertext);

        assertThat(plaintext[plaintext.length - 1]).isEqualTo((byte) 0x02);
        assertThat(Arrays.copyOf(plaintext, plaintext.length - 1)).isEqualTo(payload);
    }

    @Test
    void everyMessageUsesAFreshKeyAndSalt() {
        byte[] uaPublic = EcKeys.encode((ECPublicKey) EcKeys.generate().getPublic());
        byte[] auth = new byte[16];
        assertThat(WebPushCrypto.encrypt(new byte[] { 1 }, uaPublic, auth))
                .isNotEqualTo(WebPushCrypto.encrypt(new byte[] { 1 }, uaPublic, auth));
    }

    @Test
    void aPayloadMustFitInOneRecord() {
        byte[] uaPublic = EcKeys.encode((ECPublicKey) EcKeys.generate().getPublic());
        assertThatThrownBy(() -> WebPushCrypto.encrypt(new byte[WebPushCrypto.MAX_PAYLOAD + 1], uaPublic, new byte[16]))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
