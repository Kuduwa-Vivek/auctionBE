package com.apptware.auction.bid;

import com.apptware.auction.config.AppProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.ArrayDeque;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class BidRateLimiter {

    private final int limit;
    private final Clock clock;
    private final ConcurrentMap<Long, ArrayDeque<Long>> hits = new ConcurrentHashMap<>();

    public BidRateLimiter(AppProperties properties, Clock clock) {
        this.limit = Math.max(1, properties.getRateLimit().getBidsPerSecond());
        this.clock = clock;
    }

    public boolean allow(Long userId) {
        long now = clock.millis();
        ArrayDeque<Long> window = hits.computeIfAbsent(userId, ignored -> new ArrayDeque<>());
        synchronized (window) {
            while (!window.isEmpty() && now - window.peekFirst() >= 1000) {
                window.removeFirst();
            }
            if (window.size() >= limit) {
                return false;
            }
            window.addLast(now);
            return true;
        }
    }
}
