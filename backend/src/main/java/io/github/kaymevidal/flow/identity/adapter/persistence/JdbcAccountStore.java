package io.github.kaymevidal.flow.identity.adapter.persistence;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import io.github.kaymevidal.flow.identity.application.AccountStore;
import io.github.kaymevidal.flow.identity.application.EmailAlreadyInUseException;
import io.github.kaymevidal.flow.identity.domain.Account;
import io.github.kaymevidal.flow.identity.domain.DisplayName;
import io.github.kaymevidal.flow.identity.domain.EmailAddress;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAccountStore implements AccountStore {

    private final JdbcClient jdbcClient;

    JdbcAccountStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void add(Account account, String passwordHash) {
        OffsetDateTime createdAt = account.createdAt().atOffset(ZoneOffset.UTC);
        try {
            jdbcClient.sql("""
                            INSERT INTO flow.users (id, email, display_name, created_at)
                            VALUES (:id, :email, :displayName, :createdAt)""")
                    .param("id", account.id())
                    .param("email", account.email().value())
                    .param("displayName", account.displayName().value())
                    .param("createdAt", createdAt)
                    .update();
        } catch (DuplicateKeyException exception) {
            // The cause is dropped because the database message repeats the address.
            throw new EmailAlreadyInUseException();
        }
        jdbcClient.sql("""
                        INSERT INTO flow.password_credentials (user_id, password_hash, updated_at)
                        VALUES (:userId, :hash, :updatedAt)""")
                .param("userId", account.id())
                .param("hash", passwordHash)
                .param("updatedAt", createdAt)
                .update();
    }

    @Override
    public Optional<StoredCredential> findCredential(EmailAddress email) {
        return jdbcClient.sql("""
                        SELECT c.user_id, c.password_hash
                        FROM flow.users u JOIN flow.password_credentials c ON c.user_id = u.id
                        WHERE u.email = :email""")
                .param("email", email.value())
                .query((row, number) -> new StoredCredential(row.getObject("user_id", UUID.class),
                        row.getString("password_hash")))
                .optional();
    }

    @Override
    public Optional<Account> findById(UUID id) {
        return jdbcClient.sql("SELECT id, email, display_name, created_at FROM flow.users WHERE id = :id")
                .param("id", id)
                .query((row, number) -> new Account(row.getObject("id", UUID.class),
                        new EmailAddress(row.getString("email")),
                        new DisplayName(row.getString("display_name")),
                        row.getObject("created_at", OffsetDateTime.class).toInstant()))
                .optional();
    }

    @Override
    public boolean hasAnyAccount() {
        return jdbcClient.sql("SELECT EXISTS (SELECT 1 FROM flow.users)").query(Boolean.class).single();
    }

    @Override
    public void lockFirstAccountCreation() {
        // An advisory lock because there is no row to lock yet. The function returns nothing to read.
        jdbcClient.sql("SELECT pg_advisory_xact_lock(hashtextextended('flow.first-account', 0))")
                .query((row, number) -> true)
                .single();
    }

    @Override
    public void replacePasswordHash(UUID userId, String passwordHash, Instant updatedAt) {
        jdbcClient.sql("""
                        UPDATE flow.password_credentials SET password_hash = :hash, updated_at = :updatedAt
                        WHERE user_id = :userId""")
                .param("userId", userId)
                .param("hash", passwordHash)
                .param("updatedAt", updatedAt.atOffset(ZoneOffset.UTC))
                .update();
    }
}
