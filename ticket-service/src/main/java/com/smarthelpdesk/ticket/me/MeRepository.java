package com.smarthelpdesk.ticket.me;

import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads the caller's profile together with their tenant. The query filters by BOTH the user id and the
 * tenant id from the token (golden rule 4), so a token whose tenant does not match the profile finds nothing.
 */
@Repository
class MeRepository {

    private final JdbcClient jdbc;

    MeRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    Optional<MeResponse> findByUserAndTenant(UUID userId, UUID tenantId) {
        return jdbc.sql("""
                        SELECT p.id, p.email, p.first_name, p.last_name, p.user_type::text AS user_type,
                               t.id AS tenant_id, t.slug, t.name
                        FROM profiles p
                        JOIN tenants t ON t.id = p.tenant_id
                        WHERE p.id = :userId AND p.tenant_id = :tenantId
                        """)
                .param("userId", userId)
                .param("tenantId", tenantId)
                .query((rs, rowNum) -> new MeResponse(
                        rs.getObject("id", UUID.class),
                        rs.getString("email"),
                        rs.getString("first_name"),
                        rs.getString("last_name"),
                        rs.getString("user_type"),
                        new MeResponse.Tenant(
                                rs.getObject("tenant_id", UUID.class),
                                rs.getString("slug"),
                                rs.getString("name"))))
                .optional();
    }
}
