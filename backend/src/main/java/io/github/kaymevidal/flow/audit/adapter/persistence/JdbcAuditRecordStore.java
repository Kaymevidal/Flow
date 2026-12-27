package io.github.kaymevidal.flow.audit.adapter.persistence;

import java.sql.Types;
import java.time.ZoneOffset;

import io.github.kaymevidal.flow.audit.AuditEntry;
import io.github.kaymevidal.flow.audit.application.AuditRecordStore;
import io.github.kaymevidal.flow.audit.domain.AuditRecord;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcAuditRecordStore implements AuditRecordStore {

    private final JdbcClient jdbcClient;

    JdbcAuditRecordStore(JdbcClient jdbcClient) {
        this.jdbcClient = jdbcClient;
    }

    @Override
    public void append(AuditRecord record) {
        AuditEntry entry = record.entry();
        jdbcClient.sql("""
                        INSERT INTO flow.audit_entries (id, occurred_at, user_id, actor_type, channel, operation,
                            target_type, target_id, outcome, changed_fields)
                        VALUES (:id, :occurredAt, :userId, :actorType, :channel, :operation, :targetType, :targetId,
                            :outcome, :changedFields)""")
                .param("id", record.id())
                .param("occurredAt", record.occurredAt().atOffset(ZoneOffset.UTC))
                .param("userId", entry.userId(), Types.OTHER)
                .param("actorType", entry.actorType().name())
                .param("channel", entry.channel().name())
                .param("operation", entry.operation())
                .param("targetType", entry.targetType(), Types.VARCHAR)
                .param("targetId", entry.targetId(), Types.OTHER)
                .param("outcome", entry.outcome().name())
                .param("changedFields", entry.changedFields().stream().sorted().toArray(String[]::new))
                .update();
    }
}
