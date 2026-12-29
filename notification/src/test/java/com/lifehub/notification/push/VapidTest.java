package com.lifehub.notification.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Instant;
import java.util.Base64;

import org.junit.jupiter.api.Test;

class VapidTest {

    @Test
    void theTokenIsAnEs256JwtForThePushServiceOrigin() throws Exception {
        KeyPair keys = EcKeys.generate();
        String publicKey = EcKeys.b64(EcKeys.encode((ECPublicKey) keys.getPublic()));
        Vapid vapid = new Vapid(publicKey, EcKeys.b64(EcKeys.encode((ECPrivateKey) keys.getPrivate())),
                "mailto:admin@example.com");
        Instant now = Instant.parse("2026-11-22T10:00:00Z");

        String header = vapid.authorization(URI.create("https://fcm.googleapis.com/fcm/send/abc"), now);

        assertThat(header).startsWith("vapid t=").endsWith(", k=" + publicKey);
        String token = header.substring("vapid t=".length(), header.indexOf(','));
        String[] parts = token.split("\\.");
        String claims = new String(Base64.getUrlDecoder().decode(parts[1]), StandardCharsets.UTF_8);
        assertThat(claims).isEqualTo("{\"aud\":\"https://fcm.googleapis.com\",\"exp\":" + (now.getEpochSecond() + 43200)
                + ",\"sub\":\"mailto:admin@example.com\"}");

        Signature verifier = Signature.getInstance("SHA256withECDSAinP1363Format");
        verifier.initVerify(keys.getPublic());
        verifier.update((parts[0] + "." + parts[1]).getBytes(StandardCharsets.US_ASCII));
        assertThat(verifier.verify(Base64.getUrlDecoder().decode(parts[2]))).isTrue();
    }

    @Test
    void keysSurviveTheirRawEncoding() {
        KeyPair keys = EcKeys.generate();
        byte[] raw = EcKeys.encode((ECPublicKey) keys.getPublic());
        assertThat(raw).hasSize(65);
        assertThat(EcKeys.encode(EcKeys.publicKey(raw))).isEqualTo(raw);
        byte[] secret = EcKeys.encode((ECPrivateKey) keys.getPrivate());
        assertThat(EcKeys.privateKey(secret).getS()).isEqualTo(((ECPrivateKey) keys.getPrivate()).getS());
    }
}
