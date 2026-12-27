package io.github.kaymevidal.flow.identity.application;

public class EmailAlreadyInUseException extends RuntimeException {

    public EmailAlreadyInUseException() {
        super("E-mail address already in use");
    }
}
