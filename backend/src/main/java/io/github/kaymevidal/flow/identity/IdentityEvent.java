package io.github.kaymevidal.flow.identity;

import java.util.Objects;
import java.util.UUID;

/**
 * Public interface of the identity module: what happened to accounts and sessions. Events carry no credential and
 * never the identifier that was typed.
 */
public sealed interface IdentityEvent {

    record AccountCreated(UUID userId) implements IdentityEvent {
        public AccountCreated {
            Objects.requireNonNull(userId, "userId");
        }
    }

    record LoginSucceeded(UUID userId) implements IdentityEvent {
        public LoginSucceeded {
            Objects.requireNonNull(userId, "userId");
        }
    }

    /** @param userId null when the attempt matches no account */
    record LoginFailed(UUID userId) implements IdentityEvent {
    }

    record LoggedOut(UUID userId) implements IdentityEvent {
        public LoggedOut {
            Objects.requireNonNull(userId, "userId");
        }
    }

    /** The session reached its absolute limit. */
    record SessionExpired(UUID userId) implements IdentityEvent {
        public SessionExpired {
            Objects.requireNonNull(userId, "userId");
        }
    }

    /** An administrator of the machine replaced the password, which ended every session of the person. */
    record PasswordReset(UUID userId) implements IdentityEvent {
        public PasswordReset {
            Objects.requireNonNull(userId, "userId");
        }
    }
}
