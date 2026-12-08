package secure_vault.security;

import org.springframework.stereotype.Service;
import secure_vault.exception.TooManyRequestsException;

import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bounded in-memory sliding-window rate limiter for sensitive authentication and public share endpoints.
 */
@Service
public class RateLimitService {

    private static final int MAX_TRACKED_KEYS = 5000;
    private final Map<String, Deque<Long>> buckets = new ConcurrentHashMap<>();

    public void checkLimit(String key, int maxRequests, long windowSeconds) {
        long nowMs = Instant.now().toEpochMilli();
        long cutoffMs = nowMs - (windowSeconds * 1000L);

        if (buckets.size() > MAX_TRACKED_KEYS) {
            pruneStale(cutoffMs);
        }

        Deque<Long> timestamps = buckets.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() < cutoffMs) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= maxRequests) {
                long oldestMs = timestamps.peekFirst();
                long retryAfter = Math.max(1L, ((oldestMs + (windowSeconds * 1000L)) - nowMs + 999L) / 1000L);
                throw new TooManyRequestsException(
                        "Too many requests. Please wait " + retryAfter + " seconds before trying again.",
                        retryAfter
                );
            }
            timestamps.addLast(nowMs);
        }
    }

    private void pruneStale(long cutoffMs) {
        buckets.entrySet().removeIf(entry -> {
            Deque<Long> q = entry.getValue();
            synchronized (q) {
                while (!q.isEmpty() && q.peekFirst() < cutoffMs) {
                    q.pollFirst();
                }
                return q.isEmpty();
            }
        });
    }

    public void reset() {
        buckets.clear();
    }
}
