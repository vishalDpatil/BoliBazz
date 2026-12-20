package com.bolibazz.shared;

import java.time.Clock;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Small in-memory fixed-window limiter keyed by client address. Enough for one server (C-52);
 * it resets on restart, which is acceptable for brute-force protection of codes and sign-ins.
 */
public class FailureRateLimiter {

    private record Window(long startMillis, int count) {
    }

    private final int limit;
    private final long windowMillis;
    private final Clock clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();

    public FailureRateLimiter(int limit, long windowMillis, Clock clock) {
        this.limit = limit;
        this.windowMillis = windowMillis;
        this.clock = clock;
    }

    /** True if this key has already used up its attempts in the current window. */
    public boolean isBlocked(String key) {
        Window w = windows.get(key);
        long now = clock.millis();
        return w != null && now - w.startMillis() < windowMillis && w.count() >= limit;
    }

    public void recordAttempt(String key) {
        long now = clock.millis();
        windows.compute(key, (k, w) -> (w == null || now - w.startMillis() >= windowMillis)
                ? new Window(now, 1) : new Window(w.startMillis(), w.count() + 1));
        if (windows.size() > 50_000) {
            windows.entrySet().removeIf(e -> now - e.getValue().startMillis() >= windowMillis);
        }
    }

    public void reset() {
        windows.clear();
    }
}
