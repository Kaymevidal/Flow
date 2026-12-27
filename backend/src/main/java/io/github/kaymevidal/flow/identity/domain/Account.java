package io.github.kaymevidal.flow.identity.domain;

import java.time.Instant;
import java.util.UUID;

public record Account(UUID id, EmailAddress email, DisplayName displayName, Instant createdAt) {
}
