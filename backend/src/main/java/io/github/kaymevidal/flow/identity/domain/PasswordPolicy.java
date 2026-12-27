package io.github.kaymevidal.flow.identity.domain;

import java.util.Optional;

/**
 * Rules for a new password, with length counted in characters (code points). The password is taken exactly as typed.
 * There are no composition rules, only the refusal of the obviously guessable.
 */
public final class PasswordPolicy {

    public static final int MINIMUM_LENGTH = 15;
    public static final int MAXIMUM_LENGTH = 128;

    public enum Rule { TOO_SHORT, TOO_LONG, BLANK, SINGLE_REPEATED_CHARACTER, SAME_AS_EMAIL }

    private PasswordPolicy() {
    }

    /** @return the rule the password breaks, or nothing when it is acceptable */
    public static Optional<Rule> brokenRule(String password, EmailAddress email) {
        if (password == null || lengthOf(password) < MINIMUM_LENGTH) {
            return Optional.of(Rule.TOO_SHORT);
        }
        if (isTooLong(password)) {
            return Optional.of(Rule.TOO_LONG);
        }
        if (password.codePoints().allMatch(character -> Character.isWhitespace(character)
                || Character.isSpaceChar(character))) {
            return Optional.of(Rule.BLANK);
        }
        if (password.codePoints().distinct().count() == 1) {
            return Optional.of(Rule.SINGLE_REPEATED_CHARACTER);
        }
        if (password.equalsIgnoreCase(email.value())) {
            return Optional.of(Rule.SAME_AS_EMAIL);
        }
        return Optional.empty();
    }

    /** No account can have such a password, so it is refused before spending a hash computation on it. */
    public static boolean isTooLong(String password) {
        return lengthOf(password) > MAXIMUM_LENGTH;
    }

    private static int lengthOf(String password) {
        return password.codePointCount(0, password.length());
    }
}
