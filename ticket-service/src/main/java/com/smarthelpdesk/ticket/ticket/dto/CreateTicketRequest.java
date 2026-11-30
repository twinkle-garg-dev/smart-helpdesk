package com.smarthelpdesk.ticket.ticket.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /tickets. It has no tenant_id / user_id on purpose: identity comes from the JWT only.
 * Limits match the CHECK constraints on the tickets table. Values are trimmed before validation, so
 * "  ab  " counts as 2 characters, not 6 (otherwise the database constraint would fail with a 500).
 */
public record CreateTicketRequest(
        @NotBlank @Size(min = 3, max = 200) String title,
        @NotBlank @Size(min = 10, max = 5000) String description) {

    public CreateTicketRequest {
        title = title == null ? null : title.strip();
        description = description == null ? null : description.strip();
    }
}
