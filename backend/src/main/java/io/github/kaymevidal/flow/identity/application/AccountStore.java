package io.github.kaymevidal.flow.identity.application;

import java.util.Optional;
import java.util.UUID;

import io.github.kaymevidal.flow.identity.domain.Account;
import io.github.kaymevidal.flow.identity.domain.EmailAddress;

public interface AccountStore {

    /** @throws EmailAlreadyInUseException when another account has the same address */
    void add(Account account, String passwordHash);

    Optional<StoredCredential> findCredential(EmailAddress email);

    Optional<Account> findById(UUID id);

    record StoredCredential(UUID userId, String passwordHash) {

        @Override
        public String toString() {
            return "StoredCredential[hidden]";
        }
    }
}
