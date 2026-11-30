package com.smarthelpdesk.ticket.ticket;

import com.smarthelpdesk.ticket.common.InvalidRequestException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Position in a ticket list, for keyset pagination ("give me what comes after this row"). Unlike OFFSET it
 * stays correct when tickets are added while a client pages. It is opaque to clients: base64url of
 * "createdAt|id". It is not a secret and not trusted: every query still filters by tenant and user.
 */
record TicketCursor(Instant createdAt, UUID id) {

    static TicketCursor of(Ticket ticket) {
        return new TicketCursor(ticket.getCreatedAt(), ticket.getId());
    }

    String encode() {
        String raw = createdAt + "|" + id;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    static TicketCursor decode(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            String[] parts = raw.split("\\|", -1);
            if (parts.length != 2) {
                throw new IllegalArgumentException("wrong number of parts");
            }
            return new TicketCursor(Instant.parse(parts[0]), UUID.fromString(parts[1]));
        } catch (RuntimeException e) {
            // IllegalArgumentException (bad base64 / UUID) and DateTimeParseException both land here
            throw new InvalidRequestException("INVALID_CURSOR", "The cursor is not valid");
        }
    }
}
