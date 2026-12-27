package io.github.kaymevidal.flow.identity.application;

import java.util.UUID;

import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the account of an installation that has none (PD-18). Not a {@code @Service} on purpose: it is created only
 * for the local command, so that nothing in the running server can reach it.
 */
public class CreateFirstAccount {

    private final AccountStore accounts;
    private final CreateAccount createAccount;

    public CreateFirstAccount(AccountStore accounts, CreateAccount createAccount) {
        this.accounts = accounts;
        this.createAccount = createAccount;
    }

    /** For telling the person early; {@link #create} checks again. */
    public boolean isAvailable() {
        return !accounts.hasAnyAccount();
    }

    @Transactional
    public UUID create(String email, String displayName, String password) {
        // Without the lock, two commands could both see no account.
        accounts.lockFirstAccountCreation();
        if (accounts.hasAnyAccount()) {
            throw new AccountAlreadyExistsException();
        }
        return createAccount.create(email, displayName, password);
    }
}
