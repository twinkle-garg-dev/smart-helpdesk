package com.smarthelpdesk.ticket.ticket;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Golden rule 4: every query on tenant-owned data filters by tenant_id, so the methods below take it as a
 * parameter. Do not use the inherited findById / findAll in services: they have no tenant filter.
 * Lists go through {@link TicketSpecifications}.
 */
public interface TicketRepository extends JpaRepository<Ticket, UUID>, JpaSpecificationExecutor<Ticket> {

    Optional<Ticket> findByIdAndTenantIdAndCreatedByAndDeletedAtIsNull(UUID id, UUID tenantId, UUID createdBy);
}
