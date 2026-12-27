package io.github.kaymevidal.flow.identity.application;

public class InvalidPasswordException extends RuntimeException {

    public InvalidPasswordException() {
        super("Password does not satisfy the policy");
    }
}
