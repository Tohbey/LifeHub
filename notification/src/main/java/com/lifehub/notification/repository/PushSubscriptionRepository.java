package com.lifehub.notification.repository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import com.lifehub.starter.id.Ids;
import com.lifehub.starter.persistence.Dates;

import lombok.RequiredArgsConstructor;

/** The browsers each user turned push on in. */
@Repository
@RequiredArgsConstructor
public class PushSubscriptionRepository {

    private final JdbcClient jdbc;
    private final Clock clock;

    /** One browser's subscription. */
    public record PushSubscription(UUID id, UUID userId, String endpoint, String p256dh, String auth, String userAgent,
            Instant createdAt) {
    }

    /**
     * Saves a subscription for the user. An endpoint is unique to one browser profile, so an existing row for it
     * (perhaps another user's, after a sign-out on a shared computer) moves to this user with the new keys.
     */
    public void save(UUID userId, String endpoint, String p256dh, String auth, String userAgent) {
        jdbc.sql("""
                INSERT INTO push_subscriptions (id, user_id, endpoint, p256dh, auth, user_agent, created_at)
                VALUES (:id, :user, :endpoint, :p256dh, :auth, :agent, :now)
                ON DUPLICATE KEY UPDATE user_id = VALUES(user_id), p256dh = VALUES(p256dh), auth = VALUES(auth),
                    user_agent = VALUES(user_agent), created_at = VALUES(created_at)
                """)
                .param("id", Ids.toBytes(Ids.newId()))
                .param("user", Ids.toBytes(userId))
                .param("endpoint", endpoint)
                .param("p256dh", p256dh)
                .param("auth", auth)
                .param("agent", userAgent)
                .param("now", Dates.utc(clock.instant()))
                .update();
    }

    /** The user's subscriptions, newest first. */
    public List<PushSubscription> findByUser(UUID userId) {
        return jdbc.sql("""
                SELECT id, user_id, endpoint, p256dh, auth, user_agent, created_at
                FROM push_subscriptions WHERE user_id = :user ORDER BY created_at DESC, id DESC
                """)
                .param("user", Ids.toBytes(userId))
                .query((rs, n) -> new PushSubscription(Ids.fromBytes(rs.getBytes(1)), Ids.fromBytes(rs.getBytes(2)),
                        rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6),
                        rs.getTimestamp(7).toInstant()))
                .list();
    }

    /** Removes the user's subscription for this endpoint. Returns true if there was one. */
    public boolean deleteByUserAndEndpoint(UUID userId, String endpoint) {
        return jdbc.sql("DELETE FROM push_subscriptions WHERE user_id = :user AND endpoint = :endpoint")
                .param("user", Ids.toBytes(userId))
                .param("endpoint", endpoint)
                .update() > 0;
    }

    /** Removes one subscription, for example after the push service said it no longer exists. */
    public void deleteById(UUID id) {
        jdbc.sql("DELETE FROM push_subscriptions WHERE id = :id").param("id", Ids.toBytes(id)).update();
    }

    /** Records a successful delivery to this subscription. */
    public void markUsed(UUID id) {
        jdbc.sql("UPDATE push_subscriptions SET last_used_at = :now WHERE id = :id")
                .param("id", Ids.toBytes(id))
                .param("now", Dates.utc(clock.instant()))
                .update();
    }
}
