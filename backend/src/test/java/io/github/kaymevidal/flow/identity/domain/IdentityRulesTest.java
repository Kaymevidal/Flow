package io.github.kaymevidal.flow.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class IdentityRulesTest {

    private static final EmailAddress EMAIL = new EmailAddress("person@example.test");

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
    @CsvSource({"14,TOO_SHORT", "15,", "128,", "129,TOO_LONG"})
    void limitsTheLengthOfPasswords(int length, PasswordPolicy.Rule broken) {
        assertThat(PasswordPolicy.brokenRule(varied(length), EMAIL)).isEqualTo(Optional.ofNullable(broken));
    }

    @Test
    void countsCharactersAndKeepsSpaces() {
        assertThat(PasswordPolicy.brokenRule("\uD83D\uDE00\uD83D\uDE01".repeat(7), EMAIL))
                .contains(PasswordPolicy.Rule.TOO_SHORT);
        assertThat(PasswordPolicy.brokenRule("\uD83D\uDE00\uD83D\uDE01".repeat(64), EMAIL)).isEmpty();
        assertThat(PasswordPolicy.brokenRule("  spaces around  ", EMAIL)).isEmpty();
        assertThat(PasswordPolicy.brokenRule(null, EMAIL)).contains(PasswordPolicy.Rule.TOO_SHORT);
    }

    @Test
    void refusesTheObviouslyGuessable() {
        assertThat(PasswordPolicy.brokenRule(" ".repeat(15), EMAIL)).contains(PasswordPolicy.Rule.BLANK);
        assertThat(PasswordPolicy.brokenRule(" \t\u00a0".repeat(5), EMAIL)).contains(PasswordPolicy.Rule.BLANK);
        assertThat(PasswordPolicy.brokenRule("a".repeat(20), EMAIL))
                .contains(PasswordPolicy.Rule.SINGLE_REPEATED_CHARACTER);
        assertThat(PasswordPolicy.brokenRule("\uD83D\uDE00".repeat(15), EMAIL))
                .contains(PasswordPolicy.Rule.SINGLE_REPEATED_CHARACTER);
        assertThat(PasswordPolicy.brokenRule("Person@Example.TEST", EMAIL))
                .contains(PasswordPolicy.Rule.SAME_AS_EMAIL);
    }

    @Test
    void stripsANameAndKeepsItOutOfItsText() {
        DisplayName name = new DisplayName("  Maria da Silva \t");

        assertThat(name.value()).isEqualTo("Maria da Silva");
        assertThat(name.toString()).doesNotContain("Maria");
        assertThat(new DisplayName("\uD83D\uDE00".repeat(100)).value()).hasSize(200);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\u00a0", "Ma\u0000ria", "Ma\nria", "Ma\u001bria", "Ma\uD83D"})
    void rejectsWhatIsNotAName(String value) {
        assertThatThrownBy(() -> new DisplayName(value)).isInstanceOf(InvalidDisplayNameException.class);
    }

    @Test
    void rejectsANameThatIsTooLong() {
        assertThatThrownBy(() -> new DisplayName("a".repeat(101))).isInstanceOf(InvalidDisplayNameException.class);
    }

    private static String varied(int length) {
        return "ab".repeat(length).substring(0, length);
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
