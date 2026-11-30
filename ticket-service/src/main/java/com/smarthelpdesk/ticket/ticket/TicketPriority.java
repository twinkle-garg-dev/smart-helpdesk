package com.smarthelpdesk.ticket.ticket;

/** Mirrors the PostgreSQL enum ticket_priority (lower case on purpose, see {@link TicketStatus}). */
public enum TicketPriority {
    low,
    medium,
    high,
    urgent
}
