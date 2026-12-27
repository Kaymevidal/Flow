package io.github.kaymevidal.flow.identity.adapter.persistence;

import java.util.UUID;

import io.github.kaymevidal.flow.identity.application.PersonSessions;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * SQL on the tables of Spring Session, because its repository runs each operation in a transaction of its own. The
 * principal name of a session is the user id, and the attributes go with it by cascade.
 */
@Repository
class JdbcPersonSessions implements PersonSessions {

    private final JdbcClient jdbcClient;

    JdbcPersonSessions(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void endAll(UUID userId) {
        jdbcClient.sql("DELETE FROM flow.spring_session WHERE principal_name = :name")
                .param("name", userId.toString())
                .update();
    }
}
