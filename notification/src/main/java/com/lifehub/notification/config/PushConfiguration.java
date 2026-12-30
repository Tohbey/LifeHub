package com.lifehub.notification.config;

import java.time.Clock;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.lifehub.notification.push.PushEndpointPolicy;
import com.lifehub.notification.push.PushSender;
import com.lifehub.notification.push.Vapid;
import com.lifehub.notification.push.WebPushSender;

/** Push beans. The sender exists only when push is on and keys are set; the endpoint policy always does. */
@Configuration(proxyBeanMethods = false)
class PushConfiguration {

    @Bean
    PushEndpointPolicy pushEndpointPolicy(PushProperties properties) {
        return new PushEndpointPolicy(properties.allowedHosts());
    }

    @Bean
    @ConditionalOnExpression(PushProperties.CONFIGURED)
    PushSender pushSender(PushProperties properties, Clock clock) {
        return new WebPushSender(new Vapid(properties.vapidPublicKey(), properties.vapidPrivateKey(),
                properties.vapidSubject()), clock);
    }
}
