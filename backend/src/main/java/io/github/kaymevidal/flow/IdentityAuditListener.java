package io.github.kaymevidal.flow;

import java.util.Set;
import java.util.UUID;

import io.github.kaymevidal.flow.audit.AuditEntry;
import io.github.kaymevidal.flow.audit.AuditEntry.ActorType;
import io.github.kaymevidal.flow.audit.AuditEntry.Channel;
import io.github.kaymevidal.flow.audit.AuditEntry.Outcome;
import io.github.kaymevidal.flow.audit.AuditTrail;
import io.github.kaymevidal.flow.identity.IdentityEvent;
import io.github.kaymevidal.flow.identity.IdentityEvent.AccountCreated;
import io.github.kaymevidal.flow.identity.IdentityEvent.LoggedOut;
import io.github.kaymevidal.flow.identity.IdentityEvent.LoginFailed;
import io.github.kaymevidal.flow.identity.IdentityEvent.LoginSucceeded;
import io.github.kaymevidal.flow.identity.IdentityEvent.SessionExpired;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Turns identity events into audit entries, so that identity and audit stay unaware of each other.
 *
 * <p>It runs synchronously: a failure to record reaches the publisher. An event published inside a transaction is
 * recorded in that transaction.
 */
@Component
class IdentityAuditListener {

    private final AuditTrail auditTrail;

    IdentityAuditListener(AuditTrail auditTrail) {
        this.auditTrail = auditTrail;
    }

    @EventListener
    @Transactional
    void on(LoginSucceeded event) {
        record(event.userId(), ActorType.PERSON, Channel.WEB, "LOGIN_SUCCEEDED", Outcome.SUCCESS);
    }

    @EventListener
    @Transactional
    void on(LoginFailed event) {
        record(event.userId(), ActorType.PERSON, Channel.WEB, "LOGIN_FAILED", Outcome.FAILURE);
    }

    @EventListener
    @Transactional
    void on(LoggedOut event) {
        record(event.userId(), ActorType.PERSON, Channel.WEB, "LOGGED_OUT", Outcome.SUCCESS);
    }

    @EventListener
    @Transactional
    void on(SessionExpired event) {
        record(event.userId(), ActorType.SYSTEM, Channel.SYSTEM, "SESSION_EXPIRED", Outcome.SUCCESS);
    }

    @EventListener
    @Transactional
    void on(AccountCreated event) {
        auditTrail.record(new AuditEntry(event.userId(), ActorType.SYSTEM, Channel.SYSTEM, "ACCOUNT_CREATED",
                "USER", event.userId(), Outcome.SUCCESS, Set.of()));
    }

    private void record(UUID userId, ActorType actor, Channel channel, String operation, Outcome outcome) {
        auditTrail.record(new AuditEntry(userId, actor, channel, operation, null, null, outcome, Set.of()));
    }
}
