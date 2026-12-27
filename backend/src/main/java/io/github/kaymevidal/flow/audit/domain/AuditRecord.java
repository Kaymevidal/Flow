package io.github.kaymevidal.flow.audit.domain;

import java.time.Instant;
import java.util.UUID;

import io.github.kaymevidal.flow.audit.AuditEntry;

/** An entry as it is kept: identified and placed in time. */
public record AuditRecord(UUID id, Instant occurredAt, AuditEntry entry) {
}
