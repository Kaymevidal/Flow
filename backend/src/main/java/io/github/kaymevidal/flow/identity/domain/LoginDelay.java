package io.github.kaymevidal.flow.identity.domain;

import java.time.Duration;

/** Growing wait after repeated failures. It is capped, so it never becomes a permanent lock. */
public final class LoginDelay {

    public static final int FREE_FAILURES = 5;
    public static final Duration MAXIMUM = Duration.ofMinutes(15);

    private static final Duration FIRST = Duration.ofSeconds(1);

    private LoginDelay() {
    }

    /** @param failures consecutive failures, including the one just made */
    public static Duration after(int failures) {
        if (failures < FREE_FAILURES) {
            return Duration.ZERO;
        }
        // The shift is bounded so that a large count cannot overflow.
        Duration delay = FIRST.multipliedBy(1L << Math.min(failures - FREE_FAILURES, 20));
        return delay.compareTo(MAXIMUM) < 0 ? delay : MAXIMUM;
    }
}
