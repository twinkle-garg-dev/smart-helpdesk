package com.smarthelpdesk.ticket.auth;

import java.util.UUID;

/**
 * The caller, as proven by the verified Supabase JWT. This is the ONLY source of identity
 * (golden rule 3): never read user_id, tenant_id or user_type from a body, query string or header.
 *
 * Controllers receive it with {@code @AuthenticationPrincipal CurrentUser user}.
 */
public record CurrentUser(UUID userId, UUID tenantId, UserType userType) {
}
