package com.lifehub.notification.push;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

class PushEndpointPolicyTest {

    private final PushEndpointPolicy policy = new PushEndpointPolicy(
            List.of("fcm.googleapis.com", "push.services.mozilla.com", "push.apple.com", "notify.windows.com"));

    @Test
    void knownPushServicesAreAllowed() {
        assertThat(policy.allows("https://fcm.googleapis.com/fcm/send/abc:def")).isTrue();
        assertThat(policy.allows("https://updates.push.services.mozilla.com/wpush/v2/gAAA")).isTrue();
        assertThat(policy.allows("https://web.push.apple.com/QGx")).isTrue();
        assertThat(policy.allows("https://wns2-db5p.notify.windows.com/w/?token=x")).isTrue();
    }

    @Test
    void anythingElseIsRefused() {
        assertThat(policy.allows("http://fcm.googleapis.com/fcm/send/abc")).isFalse();
        assertThat(policy.allows("https://fcm.googleapis.com:8443/fcm/send/abc")).isFalse();
        assertThat(policy.allows("https://user@fcm.googleapis.com/fcm/send/abc")).isFalse();
        assertThat(policy.allows("https://evilfcm.googleapis.com.attacker.test/x")).isFalse();
        assertThat(policy.allows("https://notfcm.googleapis.com.evil/x")).isFalse();
        assertThat(policy.allows("https://192.168.0.96/x")).isFalse();
        assertThat(policy.allows("https://identity-workspace:8080/internal")).isFalse();
        assertThat(policy.allows("not a url")).isFalse();
        assertThat(policy.allows("https://fcm.googleapis.com/" + "a".repeat(500))).isFalse();
    }

    @Test
    void statusCodesMapToWhatToDoNext() {
        assertThat(WebPushSender.classify(201)).isEqualTo(PushSender.Result.SENT);
        assertThat(WebPushSender.classify(410)).isEqualTo(PushSender.Result.GONE);
        assertThat(WebPushSender.classify(404)).isEqualTo(PushSender.Result.GONE);
        assertThat(WebPushSender.classify(429)).isEqualTo(PushSender.Result.RETRY);
        assertThat(WebPushSender.classify(503)).isEqualTo(PushSender.Result.RETRY);
        assertThat(WebPushSender.classify(403)).isEqualTo(PushSender.Result.REJECTED);
        assertThat(WebPushSender.classify(301)).isEqualTo(PushSender.Result.REJECTED);
    }
}
