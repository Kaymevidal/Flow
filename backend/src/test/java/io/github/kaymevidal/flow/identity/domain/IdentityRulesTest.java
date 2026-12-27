package io.github.kaymevidal.flow.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class IdentityRulesTest {

    @Test
    void normalizesAnAddress() {
        assertThat(new EmailAddress("  Person@Example.TEST \t").value()).isEqualTo("person@example.test");
    }

    @Test
    void keepsTheAddressOutOfItsText() {
        assertThat(new EmailAddress("person@example.test").toString()).doesNotContain("person");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "person", "@example.test", "person@", "a@b@c", "per son@example.test",
            "person@exam\u0000ple.test"})
    void rejectsWhatIsNotAnAddress(String value) {
        assertThatThrownBy(() -> new EmailAddress(value)).isInstanceOf(InvalidEmailAddressException.class);
    }

    @Test
    void rejectsAnAddressThatIsTooLong() {
        assertThatThrownBy(() -> new EmailAddress("a".repeat(250) + "@b.test"))
                .isInstanceOf(InvalidEmailAddressException.class);
    }

    @ParameterizedTest
    @CsvSource({"14,false", "15,true", "128,true", "129,false"})
    void acceptsPasswordsByLengthOnly(int length, boolean accepted) {
        assertThat(PasswordPolicy.accepts("a".repeat(length))).isEqualTo(accepted);
    }

    @Test
    void countsCharactersAndKeepsSpaces() {
        assertThat(PasswordPolicy.accepts("\uD83D\uDE00".repeat(14))).isFalse();
        assertThat(PasswordPolicy.accepts("\uD83D\uDE00".repeat(128))).isTrue();
        assertThat(PasswordPolicy.accepts(" ".repeat(15))).isTrue();
        assertThat(PasswordPolicy.accepts(null)).isFalse();
    }

    @ParameterizedTest
    @CsvSource({"0,0", "4,0", "5,1", "6,2", "7,4", "14,512", "15,900", "1000000,900"})
    void delaysMoreAfterEachFailureUpToACap(int failures, long seconds) {
        assertThat(LoginDelay.after(failures)).isEqualTo(Duration.ofSeconds(seconds));
    }

    @Test
    void endsASessionExactlySevenDaysAfterItsCreation() {
        Instant created = Instant.parse("2026-01-01T00:00:00Z");
        Instant limit = created.plus(Duration.ofDays(7));

        assertThat(SessionLifetime.isOver(created, limit.minusMillis(1))).isFalse();
        assertThat(SessionLifetime.isOver(created, limit)).isTrue();
    }
}
