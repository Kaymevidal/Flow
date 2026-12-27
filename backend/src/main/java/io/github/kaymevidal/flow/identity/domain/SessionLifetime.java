package io.github.kaymevidal.flow.identity.domain;

import java.time.Duration;
import java.time.Instant;

/** A session ends this long after it was created, however much it is used. */
public final class SessionLifetime {

    public static final Duration ABSOLUTE_LIMIT = Duration.ofDays(7);

    private SessionLifetime() {
    }

    public static boolean isOver(Instant createdAt, Instant now) {
        return !now.isBefore(createdAt.plus(ABSOLUTE_LIMIT));
    }
}
