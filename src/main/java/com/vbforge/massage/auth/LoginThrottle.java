package com.vbforge.massage.auth;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/** Counts failed logins per "ip|email". In memory, so it is per application instance. */
@Component
public class LoginThrottle {

    private static final int MAX_FAILURES = 5;
    private static final Duration WINDOW = Duration.ofMinutes(10);
    private static final int CLEANUP_THRESHOLD = 10_000;

    private record Entry(int failures, Instant since) {}

    private final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    public boolean isBlocked(String key) {
        Entry e = entries.get(key);
        return e != null && !expired(e) && e.failures() >= MAX_FAILURES;
    }

    public void failure(String key) {
        Instant now = Instant.now();
        entries.compute(key, (k, e) -> (e == null || expired(e))
                ? new Entry(1, now)
                : new Entry(e.failures() + 1, e.since()));
        if (entries.size() > CLEANUP_THRESHOLD) {
            entries.values().removeIf(LoginThrottle::expired);
        }
    }

    public void success(String key) {
        entries.remove(key);
    }

    private static boolean expired(Entry e) {
        return e.since().plus(WINDOW).isBefore(Instant.now());
    }
}