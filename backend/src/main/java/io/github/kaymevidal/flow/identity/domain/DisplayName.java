package io.github.kaymevidal.flow.identity.domain;

/** How a person is called. Free text: not unique, and never a basis for any permission. */
public record DisplayName(String value) {

    public static final int MAXIMUM_LENGTH = 100;

    public DisplayName {
        value = normalize(value);
    }

    private static String normalize(String raw) {
        if (raw == null) {
            throw new InvalidDisplayNameException();
        }
        String name = raw.strip();
        // Non-breaking spaces survive strip(), and a name made of them would look empty.
        boolean invisible = name.codePoints().allMatch(Character::isSpaceChar);
        // A lone surrogate is not a character and the database would refuse it.
        boolean unusable = name.codePoints().anyMatch(character -> Character.isISOControl(character)
                || Character.getType(character) == Character.SURROGATE);
        if (invisible || unusable || name.codePointCount(0, name.length()) > MAXIMUM_LENGTH) {
            throw new InvalidDisplayNameException();
        }
        return name;
    }

    /** Personal data must not reach logs by accident. */
    @Override
    public String toString() {
        return "DisplayName[hidden]";
    }
}
