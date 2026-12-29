package com.lifehub.notification.service;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import com.lifehub.notification.config.PushProperties;
import com.lifehub.notification.push.PushSender;
import com.lifehub.notification.push.WebPushCrypto;
import com.lifehub.notification.repository.DeliveryAttemptRepository;
import com.lifehub.notification.repository.DeliveryAttemptRepository.PendingPush;
import com.lifehub.notification.repository.PushSubscriptionRepository;
import com.lifehub.notification.repository.PushSubscriptionRepository.PushSubscription;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.json.JsonMapper;

/**
 * Pushes queued notifications to every browser the recipient turned push on in. A delivery counts as sent once any
 * browser accepted it, so it is never repeated to the others. Subscriptions the push service says are gone are
 * forgotten. When every browser failed for a temporary reason, the delivery is retried with exponential backoff
 * (1, 2, 4... minutes) up to {@code lifehub.notification.push.max-attempts}.
 *
 * <p>The payload is the shape the Angular service worker shows as a notification: a click opens the notification's
 * link in LifeHub.
 */
@Component
@ConditionalOnExpression(PushProperties.CONFIGURED)
@RequiredArgsConstructor
@Slf4j
class PushDeliveryWorker {

    static final int BATCH_SIZE = 10;
    static final String ICON = "/icons/icon-192.png";

    private final DeliveryAttemptRepository deliveries;
    private final PushSubscriptionRepository subscriptions;
    private final PushSender sender;
    private final PushProperties properties;
    private final TransactionTemplate transactions;
    private final JsonMapper json;
    private final Clock clock;

    /** Runs every 10 seconds: sends one batch of due pushes. */
    @Scheduled(fixedDelay = 10_000)
    public void sendDuePushes() {
        transactions.executeWithoutResult(status -> deliveries.claimDuePushes(BATCH_SIZE).forEach(this::send));
    }

    /** Sends one notification to the recipient's browsers and records the outcome. */
    void send(PendingPush push) {
        List<PushSubscription> browsers = subscriptions.findByUser(push.userId());
        if (browsers.isEmpty()) {
            deliveries.markFailed(push.id(), "No push subscriptions", null);
            return;
        }
        byte[] payload = payload(push);
        boolean sent = false;
        boolean retry = false;
        for (PushSubscription browser : browsers) {
            PushSender.Result result;
            try {
                result = sender.send(browser.endpoint(), browser.p256dh(), browser.auth(), payload);
            } catch (RuntimeException ex) {
                log.warn("Push to subscription {} failed: {}", browser.id(), ex.toString());
                result = PushSender.Result.REJECTED;
            }
            switch (result) {
                case SENT -> {
                    sent = true;
                    subscriptions.markUsed(browser.id());
                }
                case GONE -> subscriptions.deleteById(browser.id());
                case RETRY -> retry = true;
                case REJECTED -> log.warn("Push service refused delivery {} to subscription {}", push.id(), browser.id());
            }
        }
        if (sent) {
            deliveries.markSent(push.id());
            return;
        }
        int attempt = push.attempts() + 1;
        Instant retryAt = !retry || attempt >= properties.maxAttempts() ? null
                : clock.instant().plus(Duration.ofMinutes(1L << Math.min(attempt - 1, 10)));
        deliveries.markFailed(push.id(), retry ? "Push service unavailable" : "No browser accepted the push", retryAt);
    }

    /** The JSON the service worker displays, kept within one encrypted record. */
    byte[] payload(PendingPush push) {
        String link = push.link() == null ? "/notifications" : push.link();
        Map<String, Object> notification = Map.of(
                "title", truncate(push.title(), 200),
                "body", truncate(push.body(), 1000),
                "icon", ICON,
                "tag", push.id().toString(),
                "data", Map.of("onActionClick",
                        Map.of("default", Map.of("operation", "navigateLastFocusedOrOpen", "url", link))));
        byte[] bytes = json.writeValueAsString(Map.of("notification", notification)).getBytes(StandardCharsets.UTF_8);
        if (bytes.length > WebPushCrypto.MAX_PAYLOAD) {
            throw new IllegalStateException("Push payload too large");
        }
        return bytes;
    }

    private static String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max - 1) + "…";
    }
}
