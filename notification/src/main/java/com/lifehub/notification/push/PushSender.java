package com.lifehub.notification.push;

/** Sends one encrypted message to one browser's push service. */
public interface PushSender {

    /** What the push service said. */
    enum Result {
        /** Accepted for delivery. */
        SENT,
        /** The subscription no longer exists (404 or 410): forget it. */
        GONE,
        /** A temporary problem (429, 5xx or no answer): try again later. */
        RETRY,
        /** Refused for good (another 4xx), for example a key mismatch. */
        REJECTED
    }

    /** Encrypts {@code payload} for the subscription and posts it. */
    Result send(String endpoint, String p256dh, String auth, byte[] payload);
}
