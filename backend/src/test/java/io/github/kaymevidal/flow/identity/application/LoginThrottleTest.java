package io.github.kaymevidal.flow.identity.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import io.github.kaymevidal.flow.identity.domain.EmailAddress;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LoginThrottleTest {

    private static final EmailAddress PERSON = new EmailAddress("person@example.test");
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    private final Clock clock = mock(Clock.class);
    private Instant now = START;
    private LoginThrottle throttle;

    @BeforeEach
    void prepare() {
        when(clock.instant()).thenAnswer(call -> now);
        throttle = new LoginThrottle(clock, 100, 4);
    }

    @Test
    void delaysAfterFiveFailuresAndAllowsAgainLater() {
        fail(PERSON, 5);
        assertRefused(PERSON, Duration.ofSeconds(1));

        now = now.plusSeconds(1);
        fail(PERSON, 1);
        assertRefused(PERSON, Duration.ofSeconds(2));
    }

    @Test
    void neverDelaysLongerThanFifteenMinutes() {
        for (int i = 0; i < 40; i++) {
            fail(PERSON, 1);
            now = now.plus(Duration.ofMinutes(15));
        }
        fail(PERSON, 1);

        assertRefused(PERSON, Duration.ofMinutes(15));
    }

    @Test
    void forgetsTheFailuresAfterASuccess() {
        fail(PERSON, 4);
        try (LoginThrottle.Attempt attempt = throttle.begin(PERSON)) {
            attempt.succeeded();
        }

        fail(PERSON, 4);
        try (LoginThrottle.Attempt attempt = throttle.begin(PERSON)) {
            assertThat(attempt).isNotNull();
        }
    }

    @Test
    void doesNotCountAnAttemptThatEndedInAnError() {
        for (int i = 0; i < 10; i++) {
            throttle.begin(PERSON).close();
        }

        assertThat(throttle.tracked()).isZero();
    }

    @Test
    void letsOnlyAsManyRunTogetherAsMayFailForFree() {
        fail(PERSON, 3);
        try (var first = throttle.begin(PERSON); var second = throttle.begin(PERSON)) {
            assertRefused(PERSON, Duration.ofSeconds(1));
        }
    }

    @Test
    void letsOnlyOneRunOnceTheDelayHasStarted() {
        fail(PERSON, 5);
        now = now.plusSeconds(1);

        try (var only = throttle.begin(PERSON)) {
            assertRefused(PERSON, Duration.ofSeconds(1));
        }
    }

    @Test
    void capsTheComputationsRunningAtOnce() {
        List<LoginThrottle.Attempt> running = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            running.add(throttle.begin(address(i)));
        }

        assertRefused(address(5), Duration.ofSeconds(1));

        running.getFirst().close();
        running.getFirst().close();
        throttle.begin(address(5));
        assertRefused(address(6), Duration.ofSeconds(1));
    }

    @Test
    void stopsGrowingAndKeepsTheAddressUnderAttack() {
        throttle = new LoginThrottle(clock, 3, 4);
        fail(PERSON, 5);

        for (int i = 0; i < 50; i++) {
            fail(address(i), 1);
        }

        assertThat(throttle.tracked()).isEqualTo(3);
        assertRefused(PERSON, Duration.ofSeconds(1));
    }

    private void fail(EmailAddress email, int times) {
        for (int i = 0; i < times; i++) {
            try (LoginThrottle.Attempt attempt = throttle.begin(email)) {
                attempt.failed();
            }
        }
    }

    private void assertRefused(EmailAddress email, Duration retryAfter) {
        assertThatThrownBy(() -> throttle.begin(email))
                .isInstanceOfSatisfying(TooManyAttemptsException.class,
                        refusal -> assertThat(refusal.retryAfter()).isEqualTo(retryAfter));
    }

    private static EmailAddress address(int number) {
        return new EmailAddress("other" + number + "@example.test");
    }
}
