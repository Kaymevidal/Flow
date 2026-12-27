package io.github.kaymevidal.flow.audit.application;

import java.time.Clock;
import java.util.UUID;

import io.github.kaymevidal.flow.audit.AuditEntry;
import io.github.kaymevidal.flow.audit.AuditTrail;
import io.github.kaymevidal.flow.audit.domain.AuditRecord;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
class RecordAuditEntry implements AuditTrail {

    private final AuditRecordStore records;
    private final Clock clock;

    RecordAuditEntry(AuditRecordStore records, Clock clock) {
        this.records = records;
        this.clock = clock;
    }

    /** Mandatory: without the caller's transaction an entry could be kept for a change that was undone. */
    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditEntry entry) {
        records.append(new AuditRecord(UUID.randomUUID(), clock.instant(), entry));
    }
}
