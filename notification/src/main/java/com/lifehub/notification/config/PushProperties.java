package com.lifehub.notification.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Browser push (Web Push with VAPID). Off until a VAPID key pair is configured; generate one with, for example,
 * {@code npx web-push generate-vapid-keys} (base64url public and private keys).
 *
 * @param enabled             send push at all
 * @param vapidPublicKey      base64url uncompressed P-256 public key; browsers subscribe with it
 * @param vapidPrivateKey     base64url 32-byte P-256 private key; keep it secret
 * @param vapidSubject        a contact for push services, a mailto: or https: URL
 * @param allowedHosts        push service hosts a subscription may point at (a host or any subdomain of it), so the
 *                            server never sends requests to an address a user made up
 * @param maxAttempts         attempts before a push delivery is marked failed
 * @param maxSubscriptionsPerUser browsers per user; the oldest is dropped when a new one is added
 */
@ConfigurationProperties("lifehub.notification.push")
public record PushProperties(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String vapidPublicKey,
        @DefaultValue("") String vapidPrivateKey,
        @DefaultValue("mailto:lifehub@localhost") String vapidSubject,
        @DefaultValue({ "fcm.googleapis.com", "push.services.mozilla.com", "push.apple.com", "notify.windows.com" })
        List<String> allowedHosts,
        @DefaultValue("5") int maxAttempts,
        @DefaultValue("10") int maxSubscriptionsPerUser) {

    /** Condition for the beans that send push: on, with both keys set. Matches {@link #configured()}. */
    public static final String CONFIGURED = "${lifehub.notification.push.enabled:false} "
            + "and '${lifehub.notification.push.vapid-public-key:}' != '' "
            + "and '${lifehub.notification.push.vapid-private-key:}' != ''";

    /** True when push is on and both keys are set. */
    public boolean configured() {
        return enabled && !vapidPublicKey.isBlank() && !vapidPrivateKey.isBlank();
    }
}
