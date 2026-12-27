package io.github.kaymevidal.flow.identity.application;

import java.time.Clock;
import java.util.UUID;

import io.github.kaymevidal.flow.identity.IdentityEvent.AccountCreated;
import io.github.kaymevidal.flow.identity.domain.Account;
import io.github.kaymevidal.flow.identity.domain.EmailAddress;
import io.github.kaymevidal.flow.identity.domain.PasswordPolicy;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Deliberately not reachable from outside: how the first account is created (PD-18) is still undecided. */
@Service
public class CreateAccount {

    private final AccountStore accounts;
    private final PasswordHasher passwords;
    private final IdentityEvents events;
    private final Clock clock;

    public CreateAccount(AccountStore accounts, PasswordHasher passwords, IdentityEvents events, Clock clock) {
        this.accounts = accounts;
        this.passwords = passwords;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public UUID create(String email, String password) {
        EmailAddress address = new EmailAddress(email);
        if (!PasswordPolicy.accepts(password)) {
            throw new InvalidPasswordException();
        }
        Account account = new Account(UUID.randomUUID(), address, clock.instant());
        accounts.add(account, passwords.hash(password));
        events.publish(new AccountCreated(account.id()));
        return account.id();
    }
}
