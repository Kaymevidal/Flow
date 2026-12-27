package io.github.kaymevidal.flow.identity.application;

public class UnknownAccountException extends RuntimeException {

    public UnknownAccountException() {
        super("No account has this e-mail address");
    }
}
