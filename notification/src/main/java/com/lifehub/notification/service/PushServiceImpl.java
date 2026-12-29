package com.lifehub.notification.service;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.lifehub.notification.config.PushProperties;
import com.lifehub.notification.model.dto.PushConfigDTO;
import com.lifehub.notification.model.dto.PushSubscriptionRequest;
import com.lifehub.notification.push.EcKeys;
import com.lifehub.notification.push.PushEndpointPolicy;
import com.lifehub.notification.repository.PushSubscriptionRepository;
import com.lifehub.notification.repository.PushSubscriptionRepository.PushSubscription;
import com.lifehub.starter.web.ApiException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class PushServiceImpl implements PushService {

    private final PushProperties properties;
    private final PushEndpointPolicy endpointPolicy;
    private final PushSubscriptionRepository subscriptions;

    /** The public key only when push is fully configured. */
    @Override
    public PushConfigDTO getConfig() {
        return properties.configured() ? new PushConfigDTO(true, properties.vapidPublicKey().strip())
                : new PushConfigDTO(false, null);
    }

    /**
     * Checks push is on, the endpoint is a known push service and the keys are well formed, saves the subscription,
     * then drops the user's oldest browsers beyond the limit.
     */
    @Override
    @Transactional
    public void subscribe(UUID userId, PushSubscriptionRequest request, String userAgent) {
        if (!properties.configured()) {
            throw ApiException.conflict("Browser notifications are not set up on this server.");
        }
        String endpoint = request.endpoint().strip();
        if (!endpointPolicy.allows(endpoint)) {
            throw ApiException.badRequest("This browser's push service is not supported.");
        }
        requireKeys(request.keys());
        subscriptions.save(userId, endpoint, request.keys().p256dh().strip(), request.keys().auth().strip(),
                userAgent == null ? null : userAgent.substring(0, Math.min(200, userAgent.length())));
        List<PushSubscription> mine = subscriptions.findByUser(userId);
        mine.stream().skip(properties.maxSubscriptionsPerUser()).forEach(s -> subscriptions.deleteById(s.id()));
    }

    @Override
    @Transactional
    public void unsubscribe(UUID userId, String endpoint) {
        if (endpoint != null && !endpoint.isBlank()) {
            subscriptions.deleteByUserAndEndpoint(userId, endpoint.strip());
        }
    }

    /** The public key must be a P-256 point and the auth secret 16 bytes, or nothing could be encrypted for them. */
    private static void requireKeys(PushSubscriptionRequest.Keys keys) {
        try {
            EcKeys.publicKey(EcKeys.unb64(keys.p256dh()));
            if (EcKeys.unb64(keys.auth()).length != 16) {
                throw new IllegalArgumentException("auth must be 16 bytes");
            }
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("The subscription keys are not valid.");
        }
    }
}
