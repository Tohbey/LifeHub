package com.lifehub.notification.model.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * A browser's push subscription, in the shape {@code PushSubscription.toJSON()} gives. {@code expirationTime} is
 * accepted and ignored: push services report an expired subscription when it is used.
 */
public record PushSubscriptionRequest(
        @NotBlank @Size(max = 500) String endpoint,
        Long expirationTime,
        @NotNull @Valid Keys keys) {

    /** The browser's public key and auth secret, base64url. */
    public record Keys(@NotBlank @Size(max = 100) String p256dh, @NotBlank @Size(max = 50) String auth) {
    }
}
