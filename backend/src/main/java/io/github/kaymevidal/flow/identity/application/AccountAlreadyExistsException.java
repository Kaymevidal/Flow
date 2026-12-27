package io.github.kaymevidal.flow.identity.application;

public class AccountAlreadyExistsException extends RuntimeException {

    public AccountAlreadyExistsException() {
        super("An account already exists");
    }
}
