package com.smarthelpdesk.ticket.ticket.dto;

import com.smarthelpdesk.ticket.ticket.Ticket;
import com.smarthelpdesk.ticket.ticket.TicketPriority;
import com.smarthelpdesk.ticket.ticket.TicketStatus;
import java.time.Instant;
import java.util.UUID;

/**
 * What a CUSTOMER sees of a ticket. Staff-only and internal fields (ai_summary, ai_suggested_reply,
 * ai_confidence, resolved_by, team_id, assigned_to, sla_due_at) are deliberately not here.
 */
public record TicketResponse(
        UUID id,
        String title,
        String description,
        TicketStatus status,
        TicketPriority priority,
        Instant createdAt,
        Instant updatedAt,
        Instant resolvedAt) {

    public static TicketResponse from(Ticket ticket) {
        return new TicketResponse(
                ticket.getId(),
                ticket.getTitle(),
                ticket.getDescription(),
                ticket.getStatus(),
                ticket.getPriority(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                ticket.getResolvedAt());
    }
}
