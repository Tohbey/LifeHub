package com.lifehub.notification.service;

import java.util.UUID;

import com.lifehub.notification.model.dto.PushConfigDTO;
import com.lifehub.notification.model.dto.PushSubscriptionRequest;

/** The signed-in user's browser push subscriptions. */
public interface PushService {

    /** Whether push is on, and the key browsers subscribe with. */
    PushConfigDTO getConfig();

    /** Saves this browser's subscription for the user. 400 for an endpoint that is not a known push service. */
    void subscribe(UUID userId, PushSubscriptionRequest request, String userAgent);

    /** Forgets this browser's subscription. Does nothing if it is not the user's. */
    void unsubscribe(UUID userId, String endpoint);
}
