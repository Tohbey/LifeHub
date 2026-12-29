package com.lifehub.notification.push;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;

import lombok.extern.slf4j.Slf4j;

/** Posts Web Push messages over HTTPS with the JDK client. Redirects are never followed. */
@Slf4j
public class WebPushSender implements PushSender {

    /** How long a push service keeps an undelivered message, in seconds. */
    static final int TTL_SECONDS = 24 * 60 * 60;

    private final Vapid vapid;
    private final HttpClient http;
    private final Clock clock;

    public WebPushSender(Vapid vapid, Clock clock) {
        this(vapid, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER).build(), clock);
    }

    WebPushSender(Vapid vapid, HttpClient http, Clock clock) {
        this.vapid = vapid;
        this.http = http;
        this.clock = clock;
    }

    @Override
    public Result send(String endpoint, String p256dh, String auth, byte[] payload) {
        URI uri = URI.create(endpoint);
        byte[] body = WebPushCrypto.encrypt(payload, EcKeys.unb64(p256dh), EcKeys.unb64(auth));
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(10))
                .header("Authorization", vapid.authorization(uri, clock.instant()))
                .header("Content-Encoding", "aes128gcm")
                .header("Content-Type", "application/octet-stream")
                .header("TTL", String.valueOf(TTL_SECONDS))
                .header("Urgency", "normal")
                .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                .build();
        try {
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            return classify(status);
        } catch (IOException ex) {
            log.debug("Push to {} failed: {}", uri.getHost(), ex.toString());
            return Result.RETRY;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return Result.RETRY;
        }
    }

    /** Maps a push service's status code to what to do next. */
    static Result classify(int status) {
        if (status >= 200 && status < 300) {
            return Result.SENT;
        }
        if (status == 404 || status == 410) {
            return Result.GONE;
        }
        if (status == 429 || status >= 500) {
            return Result.RETRY;
        }
        return Result.REJECTED;
    }
}
