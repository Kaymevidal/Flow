package io.github.kaymevidal.flow;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

/** Real time until a test moves or stops it. */
final class MutableClock extends Clock {

    private volatile Duration offset = Duration.ZERO;
    private volatile Instant stoppedAt;

    void reset() {
        offset = Duration.ZERO;
        stoppedAt = null;
    }

    void stop() {
        stoppedAt = instant();
        offset = Duration.ZERO;
    }

    void advance(Duration amount) {
        offset = offset.plus(amount);
    }

    @Override
    public Instant instant() {
        Instant base = stoppedAt != null ? stoppedAt : Instant.now().truncatedTo(ChronoUnit.MICROS);
        return base.plus(offset);
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        throw new UnsupportedOperationException();
    }
}
