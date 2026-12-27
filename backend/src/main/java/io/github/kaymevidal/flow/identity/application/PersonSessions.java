package io.github.kaymevidal.flow.identity.application;

import java.util.UUID;

/** The stored sessions of a person, wherever the request that uses them is being served. */
public interface PersonSessions {

    /** Joins the caller's transaction. */
    void endAll(UUID userId);
}
