package io.github.kaymevidal.flow.identity.application;

/** Says nothing about whether the account exists. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid credentials");
    }
}
