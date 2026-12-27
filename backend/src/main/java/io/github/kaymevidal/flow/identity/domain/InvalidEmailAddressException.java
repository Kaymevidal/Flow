package io.github.kaymevidal.flow.identity.domain;

public class InvalidEmailAddressException extends RuntimeException {

    public InvalidEmailAddressException() {
        super("Invalid e-mail address");
    }
}
