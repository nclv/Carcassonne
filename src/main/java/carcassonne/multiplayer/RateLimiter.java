package carcassonne.multiplayer;

import java.util.function.LongSupplier;

/**
 * A token bucket: it allows short bursts and a steady rate, and refuses everything above.
 */
final class RateLimiter {
    private static final double NANOSECONDS_PER_SECOND = 1_000_000_000.0;

    private final int burst;
    private final int perSecond;
    private final LongSupplier nanoClock;
    private double tokens;
    private long lastRefill;

    RateLimiter(int burst, int perSecond, LongSupplier nanoClock) {
        this.burst = burst;
        this.perSecond = perSecond;
        this.nanoClock = nanoClock;
        tokens = burst;
        lastRefill = nanoClock.getAsLong();
    }

    /** Takes one token if there is one. */
    synchronized boolean tryAcquire() {
        long now = nanoClock.getAsLong();
        tokens = Math.min(burst, tokens + (now - lastRefill) / NANOSECONDS_PER_SECOND * perSecond);
        lastRefill = now;
        if (tokens < 1) {
            return false;
        }
        tokens--;
        return true;
    }
}
