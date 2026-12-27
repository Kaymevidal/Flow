package io.github.kaymevidal.flow.audit;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * What happened, without the content involved. The audit module adds the identifier and the instant.
 *
 * @param userId        null when an attempt matches no account
 * @param operation     stable name such as {@code TASK_CREATED}
 * @param targetType    null when the operation has no target, together with {@code targetId}
 * @param changedFields names of the changed fields, never their values
 */
public record AuditEntry(UUID userId, ActorType actorType, Channel channel, String operation, String targetType,
        UUID targetId, Outcome outcome, Set<String> changedFields) {

    public enum ActorType { PERSON, AGENT, SYSTEM }

    public enum Channel { WEB, SYSTEM }

    public enum Outcome { SUCCESS, FAILURE }

    public AuditEntry {
        Objects.requireNonNull(actorType, "actorType");
        Objects.requireNonNull(channel, "channel");
        Objects.requireNonNull(operation, "operation");
        Objects.requireNonNull(outcome, "outcome");
        changedFields = Set.copyOf(changedFields);
    }
}
