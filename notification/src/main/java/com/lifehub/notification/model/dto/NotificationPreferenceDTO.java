package com.lifehub.notification.model.dto;

import jakarta.validation.constraints.NotNull;

import com.lifehub.notification.model.entity.NotificationType;

/**
 * Whether one type of notification is shown in the app, sent by email and pushed to the user's browsers.
 * {@code push} is always set in responses; in a request, leaving it out keeps the current setting.
 */
public record NotificationPreferenceDTO(@NotNull NotificationType type, boolean inApp, boolean email, Boolean push) {

    /** True when push is on. */
    public boolean pushOn() {
        return Boolean.TRUE.equals(push);
    }
}
