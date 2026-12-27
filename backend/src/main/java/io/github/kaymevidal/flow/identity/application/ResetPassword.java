package io.github.kaymevidal.flow.identity.application;

import java.time.Clock;
import java.util.UUID;

import io.github.kaymevidal.flow.identity.IdentityEvent.PasswordReset;
import io.github.kaymevidal.flow.identity.application.AccountStore.StoredCredential;
import io.github.kaymevidal.flow.identity.domain.EmailAddress;
import io.github.kaymevidal.flow.identity.domain.PasswordPolicy;

import org.springframework.transaction.annotation.Transactional;

/**
 * Recovery of access by someone who administers the machine: no proof of the old password. Like
 * {@link CreateFirstAccount}, it exists only for the local command.
 */
public class ResetPassword {

    private final AccountStore accounts;
    private final PasswordHasher passwords;
    private final PersonSessions sessions;
    private final IdentityEvents events;
    private final Clock clock;

    public ResetPassword(AccountStore accounts, PasswordHasher passwords, PersonSessions sessions,
            IdentityEvents events, Clock clock) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.sessions = sessions;
        this.events = events;
        this.clock = clock;
    }

    public boolean isKnown(String email) {
        return accounts.findCredential(new EmailAddress(email)).isPresent();
    }

    /** The new hash, the end of the sessions and the audit entry are confirmed or undone together. */
    @Transactional
    public void reset(String email, String password) {
        EmailAddress address = new EmailAddress(email);
        UUID userId = accounts.findCredential(address).map(StoredCredential::userId)
                .orElseThrow(UnknownAccountException::new);
        PasswordPolicy.brokenRule(password, address).ifPresent(rule -> {
            throw new InvalidPasswordException(rule);
        });
        // A login that checked the old password just before this commits can still save its session afterwards.
        // That is why the person is told to stop the server first.
        accounts.replacePasswordHash(userId, passwords.hash(password), clock.instant());
        sessions.endAll(userId);
        events.publish(new PasswordReset(userId));
    }
}
