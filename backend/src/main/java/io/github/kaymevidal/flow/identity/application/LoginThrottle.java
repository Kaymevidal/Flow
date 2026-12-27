package io.github.kaymevidal.flow.identity.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;

import io.github.kaymevidal.flow.identity.domain.EmailAddress;
import io.github.kaymevidal.flow.identity.domain.LoginDelay;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

/**
 * Limits attempts per address, whether or not it has an account, and the hash computations running at once.
 * Kept in memory: a restart forgets the counts.
 */
@Service
public class LoginThrottle {

    static final int MAXIMUM_TRACKED = 10_000;
    /** Each computation takes about 19 MiB, so this also bounds the memory spent on hashing. */
    static final int MAXIMUM_SIMULTANEOUS = 4;

    private static final Duration BUSY_RETRY = Duration.ofSeconds(1);

    private final Map<EmailAddress, History> histories = new LinkedHashMap<>(16, 0.75f, true);
    private final Semaphore computations;
    private final int maximumTracked;
    private final Clock clock;

    @Autowired
    public LoginThrottle(Clock clock) {
        this(clock, MAXIMUM_TRACKED, MAXIMUM_SIMULTANEOUS);
    }

    LoginThrottle(Clock clock, int maximumTracked, int maximumSimultaneous) {
        this.clock = clock;
        this.maximumTracked = maximumTracked;
        this.computations = new Semaphore(maximumSimultaneous);
    }

    /**
     * Reserves an attempt before the password is checked, so that simultaneous requests cannot all pass the limit.
     * The attempt must be closed.
     */
    public synchronized Attempt begin(EmailAddress email) {
        History history = histories.get(email);
        if (history != null) {
            Duration wait = Duration.between(clock.instant(), history.blockedUntil);
            if (wait.isPositive()) {
                throw new TooManyAttemptsException(wait);
            }
            // Only as many may run together as could still fail for free; past that, one at a time.
            if (history.running >= Math.max(1, LoginDelay.FREE_FAILURES - history.failures)) {
                throw new TooManyAttemptsException(BUSY_RETRY);
            }
        }
        if (!computations.tryAcquire()) {
            throw new TooManyAttemptsException(BUSY_RETRY);
        }
        if (history == null) {
            makeRoom();
            history = new History();
            histories.put(email, history);
        }
        history.running++;
        return new Attempt(email, history);
    }

    synchronized int tracked() {
        return histories.size();
    }

    /**
     * Forgets the address with the fewest failures, the least recently used among equals. A flood of new addresses
     * therefore does not erase the delay of an address under attack.
     */
    private void makeRoom() {
        if (histories.size() < maximumTracked) {
            return;
        }
        History victim = null;
        EmailAddress victimEmail = null;
        for (Iterator<Map.Entry<EmailAddress, History>> entries = histories.entrySet().iterator();
                entries.hasNext();) {
            Map.Entry<EmailAddress, History> entry = entries.next();
            History candidate = entry.getValue();
            if (candidate.running == 0 && (victim == null || candidate.failures < victim.failures)) {
                victim = candidate;
                victimEmail = entry.getKey();
                if (victim.failures <= 1) {
                    break;
                }
            }
        }
        if (victimEmail != null) {
            histories.remove(victimEmail);
        }
    }

    private static final class History {

        private int failures;
        private int running;
        private Instant blockedUntil = Instant.MIN;
    }

    /** Closing without an outcome, after an unexpected error, counts neither way. */
    public final class Attempt implements AutoCloseable {

        private final EmailAddress email;
        private final History history;
        private boolean closed;

        private Attempt(EmailAddress email, History history) {
            this.email = email;
            this.history = history;
        }

        public void failed() {
            synchronized (LoginThrottle.this) {
                history.failures++;
                history.blockedUntil = clock.instant().plus(LoginDelay.after(history.failures));
            }
        }

        public void succeeded() {
            synchronized (LoginThrottle.this) {
                history.failures = 0;
                history.blockedUntil = Instant.MIN;
            }
        }

        @Override
        public void close() {
            synchronized (LoginThrottle.this) {
                if (closed) {
                    return;
                }
                closed = true;
                history.running--;
                computations.release();
                if (history.running == 0 && history.failures == 0) {
                    histories.remove(email, history);
                }
            }
        }
    }
}
