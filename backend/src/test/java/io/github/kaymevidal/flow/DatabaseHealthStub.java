package io.github.kaymevidal.flow;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;

/** Stands in for the real database check so health behaviour can be tested without a database. */
class DatabaseHealthStub implements HealthIndicator {

    static final String INTERNAL_DETAIL = "connection to internal-database-host refused";

    private volatile boolean available = true;

    void becomeAvailable() {
        available = true;
    }

    void becomeUnavailable() {
        available = false;
    }

    @Override
    public Health health() {
        if (available) {
            return Health.up().build();
        }
        return Health.down().withDetail("error", INTERNAL_DETAIL).build();
    }
}
