package io.github.kaymevidal.flow.identity.domain;

import java.util.Locale;

/** Normalized e-mail address: the form that is stored and compared. */
public record EmailAddress(String value) {

    private static final int MAXIMUM_LENGTH = 254;

    public EmailAddress {
        value = normalize(value);
    }

    private static String normalize(String raw) {
        if (raw == null) {
            throw new InvalidEmailAddressException();
        }
        String email = raw.strip().toLowerCase(Locale.ROOT);
        int at = email.indexOf('@');
        boolean oneSeparator = at > 0 && at == email.lastIndexOf('@') && at < email.length() - 1;
        boolean hasBlankOrControl = email.codePoints().anyMatch(character -> Character.isWhitespace(character)
                || Character.isSpaceChar(character) || Character.isISOControl(character));
        if (!oneSeparator || hasBlankOrControl || email.length() > MAXIMUM_LENGTH) {
            throw new InvalidEmailAddressException();
        }
        return email;
    }

    /** Personal data must not reach logs by accident. */
    @Override
    public String toString() {
        return "EmailAddress[hidden]";
    }
}
