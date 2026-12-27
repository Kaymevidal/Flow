package io.github.kaymevidal.flow.audit.application;

import io.github.kaymevidal.flow.audit.domain.AuditRecord;

/** Append only, on purpose. */
public interface AuditRecordStore {

    void append(AuditRecord record);
}
