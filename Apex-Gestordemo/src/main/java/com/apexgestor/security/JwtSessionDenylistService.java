package com.apexgestor.security;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Duration;
import java.time.Instant;
import org.springframework.stereotype.Service;

/**
 * Cache TTL em memoria para revogacao imediata de access tokens JWT no logout e na desativacao de usuarios.
 */
@Service
public class JwtSessionDenylistService {

    private static final Duration DENYLIST_TTL = Duration.ofMinutes(35);

    private final Cache<String, Boolean> revokedSids = Caffeine.newBuilder()
            .expireAfterWrite(DENYLIST_TTL)
            .maximumSize(100_000)
            .build();

    private final Cache<Long, Long> userRevokedAtNanos = Caffeine.newBuilder()
            .expireAfterWrite(DENYLIST_TTL)
            .maximumSize(50_000)
            .build();

    private final Cache<Long, Long> userRevokedAtEpochSecond = Caffeine.newBuilder()
            .expireAfterWrite(DENYLIST_TTL)
            .maximumSize(50_000)
            .build();

    private final Cache<String, Long> issuedNanosBySid = Caffeine.newBuilder()
            .expireAfterWrite(DENYLIST_TTL)
            .maximumSize(100_000)
            .build();

    public void recordTokenIssued(String sid) {
        if (sid == null || sid.isBlank()) {
            return;
        }
        issuedNanosBySid.put(sid.trim(), System.nanoTime());
    }

    public void revokeSession(String sid) {
        if (sid == null || sid.isBlank()) {
            return;
        }
        revokedSids.put(sid.trim(), Boolean.TRUE);
    }

    public void revokeUserSessions(Long userId) {
        if (userId == null) {
            return;
        }
        userRevokedAtNanos.put(userId, System.nanoTime());
        userRevokedAtEpochSecond.put(userId, Instant.now().getEpochSecond());
    }

    public boolean isRevoked(String sid, Long userId, long issuedAtEpochSecond) {
        if (sid != null && !sid.isBlank() && Boolean.TRUE.equals(revokedSids.getIfPresent(sid.trim()))) {
            return true;
        }
        if (userId == null) {
            return false;
        }
        Long revokedNano = userRevokedAtNanos.getIfPresent(userId);
        if (revokedNano != null && sid != null && !sid.isBlank()) {
            Long issuedNano = issuedNanosBySid.getIfPresent(sid.trim());
            if (issuedNano != null) {
                return issuedNano <= revokedNano;
            }
        }
        Long revokedEpoch = userRevokedAtEpochSecond.getIfPresent(userId);
        return revokedEpoch != null && issuedAtEpochSecond <= revokedEpoch;
    }
}
