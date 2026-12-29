package com.lifehub.notification.push;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.time.Duration;
import java.time.Instant;

/**
 * Voluntary application server identification (RFC 8292): the signed token that tells a push service which server
 * sends the message. Tokens are ES256 JWTs for the push service's origin, valid for 12 hours.
 */
public final class Vapid {

    static final Duration TOKEN_LIFETIME = Duration.ofHours(12);

    private final ECPrivateKey privateKey;
    private final String publicKey;
    private final String subject;

    /**
     * @param publicKey  base64url uncompressed public key, as given to browsers
     * @param privateKey base64url 32-byte private key
     * @param subject    a contact for the push service, such as mailto:admin@example.com
     */
    public Vapid(String publicKey, String privateKey, String subject) {
        this.privateKey = EcKeys.privateKey(EcKeys.unb64(privateKey));
        EcKeys.publicKey(EcKeys.unb64(publicKey)); // fail fast on a malformed key
        this.publicKey = publicKey.strip();
        this.subject = subject;
    }

    /** The base64url public key browsers subscribe with (applicationServerKey). */
    public String publicKey() {
        return publicKey;
    }

    /** The Authorization header value for a request to this endpoint. */
    public String authorization(URI endpoint, Instant now) {
        return "vapid t=" + token(endpoint, now) + ", k=" + publicKey;
    }

    /** A signed JWT whose audience is the endpoint's origin. */
    String token(URI endpoint, Instant now) {
        String audience = endpoint.getScheme() + "://" + endpoint.getHost()
                + (endpoint.getPort() == -1 ? "" : ":" + endpoint.getPort());
        String header = b64("{\"typ\":\"JWT\",\"alg\":\"ES256\"}");
        String claims = b64("{\"aud\":\"" + json(audience) + "\",\"exp\":" + now.plus(TOKEN_LIFETIME).getEpochSecond()
                + ",\"sub\":\"" + json(subject) + "\"}");
        String signingInput = header + "." + claims;
        try {
            // P1363 format is the raw R || S a JWT needs, not DER.
            Signature signer = Signature.getInstance("SHA256withECDSAinP1363Format");
            signer.initSign(privateKey);
            signer.update(signingInput.getBytes(StandardCharsets.US_ASCII));
            return signingInput + "." + EcKeys.b64(signer.sign());
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("VAPID signing failed", ex);
        }
    }

    private static String b64(String json) {
        return EcKeys.b64(json.getBytes(StandardCharsets.UTF_8));
    }

    /** Escapes the two characters that could break out of a JSON string. */
    private static String json(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
