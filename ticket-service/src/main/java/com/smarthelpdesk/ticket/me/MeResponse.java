package com.smarthelpdesk.ticket.me;

import java.util.UUID;

/**
 * GET /me: who the caller is and which tenant (portal) they belong to. The UI uses it to show the tenant
 * name and to notice a user who opened another company's portal URL. Team memberships (staff) come in M8.
 */
public record MeResponse(
        UUID userId,
        String email,
        String firstName,
        String lastName,
        String userType,
        Tenant tenant) {

    public record Tenant(UUID id, String slug, String name) {
    }
}
