package io.github.kaymevidal.flow.identity.domain;

public class InvalidDisplayNameException extends RuntimeException {

    public InvalidDisplayNameException() {
        super("Invalid display name");
    }
}
