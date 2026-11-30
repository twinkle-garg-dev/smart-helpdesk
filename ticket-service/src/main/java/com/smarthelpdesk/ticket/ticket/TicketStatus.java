package com.smarthelpdesk.ticket.ticket;

/**
 * Mirrors the PostgreSQL enum ticket_status. The constants are lower case ON PURPOSE: Hibernate writes
 * enum.name(), and the database labels are lower case, so names and labels are then identical (and the
 * JSON value is the same string). Allowed transitions: docs/TECH_SPEC.md section 5.
 */
public enum TicketStatus {
    open,
    ai_processing,
    auto_resolved,
    assigned,
    in_progress,
    resolved,
    closed,
    escalated
}
