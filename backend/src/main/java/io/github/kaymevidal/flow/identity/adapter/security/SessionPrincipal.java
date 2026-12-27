package io.github.kaymevidal.flow.identity.adapter.security;

import java.io.Serializable;
import java.security.Principal;
import java.util.UUID;

/** Everything about a person that is stored in the session. */
public record SessionPrincipal(UUID userId) implements Principal, Serializable {

    @Override
    public String getName() {
        return userId.toString();
    }
}
