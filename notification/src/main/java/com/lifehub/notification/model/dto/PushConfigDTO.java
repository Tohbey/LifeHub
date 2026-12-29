package com.lifehub.notification.model.dto;

/**
 * Whether this server sends browser push, and the key to subscribe with.
 *
 * @param publicKey base64url VAPID public key (the browser's applicationServerKey), or null when push is off
 */
public record PushConfigDTO(boolean enabled, String publicKey) {
}
