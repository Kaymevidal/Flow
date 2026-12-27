package io.github.kaymevidal.flow.identity.application;

import io.github.kaymevidal.flow.identity.domain.PasswordPolicy;

/** Says which rule was broken and never carries the password. */
public class InvalidPasswordException extends RuntimeException {

    private final PasswordPolicy.Rule rule;

    public InvalidPasswordException(PasswordPolicy.Rule rule) {
        super("Password breaks the rule " + rule);
        this.rule = rule;
    }

    public PasswordPolicy.Rule rule() {
        return rule;
    }
}
