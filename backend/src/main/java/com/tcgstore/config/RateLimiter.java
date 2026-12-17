package com.tcgstore.config;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Small in-memory sliding-window limiter. Fine for one backend replica; use Redis/bucket4j if you scale out. */
public class RateLimiter {
    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();

    /** @return true if the request is allowed (and counts it), false if the key is over its limit */
    public boolean allow(String key, int max, long windowMillis) { return allow(key, max, windowMillis, System.currentTimeMillis()); }

    boolean allow(String key, int max, long windowMillis, long now) {
        Deque<Long> q = hits.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (q) {
            while (!q.isEmpty() && now - q.peekFirst() > windowMillis) q.pollFirst();
            if (q.size() >= max) return false;
            q.addLast(now);
            return true;
        }
    }

    /** Drops keys with no recent hits so the map doesn't grow forever. */
    public void cleanup(long windowMillis) {
        long now = System.currentTimeMillis();
        hits.entrySet().removeIf(e -> { synchronized (e.getValue()) { return e.getValue().isEmpty() || now - e.getValue().peekLast() > windowMillis; } });
    }
}
