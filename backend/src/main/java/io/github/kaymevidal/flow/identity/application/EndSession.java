package io.github.kaymevidal.flow.identity.application;

import java.util.UUID;

import io.github.kaymevidal.flow.identity.IdentityEvent.LoggedOut;
import io.github.kaymevidal.flow.identity.IdentityEvent.SessionExpired;

import org.springframework.stereotype.Service;

/** Reports a session that was already ended: ending it never depends on the report succeeding. */
@Service
public class EndSession {

    private final IdentityEvents events;

    public EndSession(IdentityEvents events) {
        this.events = events;
    }

    public void loggedOut(UUID userId) {
        events.publish(new LoggedOut(userId));
    }

    public void expired(UUID userId) {
        events.publish(new SessionExpired(userId));
    }
}
