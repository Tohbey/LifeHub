package com.lifehub.notification.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionTemplate;

import com.lifehub.notification.config.PushProperties;
import com.lifehub.notification.push.PushSender;
import com.lifehub.notification.repository.DeliveryAttemptRepository;
import com.lifehub.notification.repository.DeliveryAttemptRepository.PendingPush;
import com.lifehub.notification.repository.PushSubscriptionRepository;
import com.lifehub.notification.repository.PushSubscriptionRepository.PushSubscription;

import tools.jackson.databind.json.JsonMapper;

class PushDeliveryWorkerTest {

    private static final Instant NOW = Instant.parse("2026-11-22T10:00:00Z");

    private final DeliveryAttemptRepository deliveries = mock(DeliveryAttemptRepository.class);
    private final PushSubscriptionRepository subscriptions = mock(PushSubscriptionRepository.class);
    private final PushSender sender = mock(PushSender.class);
    private final PushDeliveryWorker worker = new PushDeliveryWorker(deliveries, subscriptions, sender,
            new PushProperties(true, "pk", "sk", "mailto:x@y.z", List.of(), 3, 10), mock(TransactionTemplate.class),
            JsonMapper.builder().build(), Clock.fixed(NOW, ZoneOffset.UTC));
    private final UUID user = UUID.randomUUID();
    private final PendingPush push = new PendingPush(UUID.randomUUID(), 0, user, "Goal reached: Holiday",
            "\"Holiday\" has reached its target.", "/finance/savings/1");

    @Test
    void oneAcceptingBrowserIsEnoughAndGoneOnesAreForgotten() {
        PushSubscription phone = browser();
        PushSubscription laptop = browser();
        when(subscriptions.findByUser(user)).thenReturn(List.of(phone, laptop));
        when(sender.send(eq(phone.endpoint()), any(), any(), any())).thenReturn(PushSender.Result.GONE);
        when(sender.send(eq(laptop.endpoint()), any(), any(), any())).thenReturn(PushSender.Result.SENT);

        worker.send(push);

        verify(subscriptions).deleteById(phone.id());
        verify(subscriptions).markUsed(laptop.id());
        verify(deliveries).markSent(push.id());
    }

    @Test
    void aTemporaryFailureIsRetriedWithBackoff() {
        PushSubscription phone = browser();
        when(subscriptions.findByUser(user)).thenReturn(List.of(phone));
        when(sender.send(any(), any(), any(), any())).thenReturn(PushSender.Result.RETRY);

        worker.send(push);

        verify(deliveries).markFailed(push.id(), "Push service unavailable", NOW.plusSeconds(60));
        verify(deliveries, never()).markSent(any());
    }

    @Test
    void noBrowsersMeansFailedForGood() {
        when(subscriptions.findByUser(user)).thenReturn(List.of());
        worker.send(push);
        verify(deliveries).markFailed(eq(push.id()), eq("No push subscriptions"), isNull());
    }

    @Test
    void thePayloadIsWhatTheAngularServiceWorkerShows() {
        String json = new String(worker.payload(push), StandardCharsets.UTF_8);
        assertThat(json).contains("\"title\":\"Goal reached: Holiday\"", "\"icon\":\"/icons/icon-192.png\"",
                "\"operation\":\"navigateLastFocusedOrOpen\"", "\"url\":\"/finance/savings/1\"");
    }

    private PushSubscription browser() {
        UUID id = UUID.randomUUID();
        return new PushSubscription(id, user, "https://fcm.googleapis.com/fcm/send/" + id, "p256dh", "auth", null, NOW);
    }
}
