package io.github.kaymevidal.flow.identity.adapter.persistence;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import io.github.kaymevidal.flow.identity.application.AccountStore;
import io.github.kaymevidal.flow.identity.application.EmailAlreadyInUseException;
import io.github.kaymevidal.flow.identity.domain.Account;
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
            jdbcClient.sql("INSERT INTO flow.users (id, email, created_at) VALUES (:id, :email, :createdAt)")
                    .param("id", account.id())
                    .param("email", account.email().value())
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
        return jdbcClient.sql("SELECT id, email, created_at FROM flow.users WHERE id = :id")
                .param("id", id)
                .query((row, number) -> new Account(row.getObject("id", UUID.class),
                        new EmailAddress(row.getString("email")),
                        row.getObject("created_at", OffsetDateTime.class).toInstant()))
                .optional();
    }
}
