package io.github.kaymevidal.flow.audit;

/** Public interface of the audit module. It only appends. */
public interface AuditTrail {

    /** Joins the caller's transaction, so that a change and its audit entry are confirmed or undone together. */
    void record(AuditEntry entry);
}
