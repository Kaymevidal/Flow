package io.github.kaymevidal.flow.identity.application;

import java.util.Optional;
import java.util.UUID;

import io.github.kaymevidal.flow.identity.IdentityEvent.LoginFailed;
import io.github.kaymevidal.flow.identity.IdentityEvent.LoginSucceeded;
import io.github.kaymevidal.flow.identity.application.AccountStore.StoredCredential;
import io.github.kaymevidal.flow.identity.domain.EmailAddress;

import org.springframework.stereotype.Service;

/**
 * Checks a credential. Not transactional on purpose: no connection is held while hashing, and a failure stays
 * recorded although this method ends with an exception.
 */
@Service
public class Authenticate {

    private final AccountStore accounts;
    private final PasswordHasher passwords;
    private final LoginThrottle throttle;
    private final IdentityEvents events;
    /** Checked when there is no account, so that both cases cost the same. */
    private final String dummyHash;

    public Authenticate(AccountStore accounts, PasswordHasher passwords, LoginThrottle throttle,
            IdentityEvents events) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.throttle = throttle;
        this.events = events;
        this.dummyHash = passwords.hash(UUID.randomUUID().toString());
    }

    public UUID authenticate(String email, String password) {
        EmailAddress address = new EmailAddress(email);
        try (LoginThrottle.Attempt attempt = throttle.begin(address)) {
            Optional<StoredCredential> credential = accounts.findCredential(address);
            boolean matches = passwords.matches(password,
                    credential.map(StoredCredential::passwordHash).orElse(dummyHash));
            if (credential.isEmpty() || !matches) {
                attempt.failed();
                events.publish(new LoginFailed(credential.map(StoredCredential::userId).orElse(null)));
                throw new InvalidCredentialsException();
            }
            UUID userId = credential.get().userId();
            events.publish(new LoginSucceeded(userId));
            attempt.succeeded();
            return userId;
        }
    }
}
