package io.github.kaymevidal.flow.identity.domain;

/** Length only, counted in characters (code points). The password is taken exactly as typed. */
public final class PasswordPolicy {

    public static final int MINIMUM_LENGTH = 15;
    public static final int MAXIMUM_LENGTH = 128;

    private PasswordPolicy() {
    }

    public static boolean accepts(String password) {
        if (password == null) {
            return false;
        }
        return lengthOf(password) >= MINIMUM_LENGTH && !isTooLong(password);
    }

    /** No account can have such a password, so it is refused before spending a hash computation on it. */
    public static boolean isTooLong(String password) {
        return lengthOf(password) > MAXIMUM_LENGTH;
    }

    private static int lengthOf(String password) {
        return password.codePointCount(0, password.length());
    }
}
