package com.smarthelpdesk.ticket.events;

import java.util.List;
import java.util.UUID;

/**
 * Payload of ticket.created v1 (shared/events/ticket.created.v1.json).
 *
 * @param customerFirstName may be null: profiles.first_name is optional
 * @param title             UNTRUSTED customer text, treated as data by the AI Agent
 * @param description       UNTRUSTED customer text, treated as data by the AI Agent
 * @param categories        the tenant's active categories, so the AI Agent never needs this service's database
 */
public record TicketCreatedPayload(
        UUID ticketId,
        UUID customerId,
        String customerFirstName,
        String title,
        String description,
        List<CategoryInfo> categories) {

    /** @param description may be null: categories.description is optional */
    public record CategoryInfo(String name, String description, boolean allowAutoResolve) {
    }
}
