package com.smarthelpdesk.ticket.ticket;

import com.smarthelpdesk.ticket.auth.CurrentUser;
import com.smarthelpdesk.ticket.common.CorrelationIdFilter;
import com.smarthelpdesk.ticket.common.CursorPage;
import com.smarthelpdesk.ticket.ticket.dto.CreateTicketRequest;
import com.smarthelpdesk.ticket.ticket.dto.TicketResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Thin: HTTP in, HTTP out. Identity arrives as CurrentUser (from the JWT); rules live in TicketService. */
@RestController
@RequestMapping("/api/v1/tickets")
class TicketController {

    private final TicketService service;

    TicketController(TicketService service) {
        this.service = service;
    }

    @PostMapping
    ResponseEntity<TicketResponse> create(@AuthenticationPrincipal CurrentUser user,
                                          @Valid @RequestBody CreateTicketRequest request,
                                          HttpServletRequest http) {
        Ticket ticket = service.create(user, request, CorrelationIdFilter.uuidOf(http));
        return ResponseEntity
                .created(URI.create("/api/v1/tickets/" + ticket.getId()))
                .body(TicketResponse.from(ticket));
    }

    @GetMapping
    CursorPage<TicketResponse> list(@AuthenticationPrincipal CurrentUser user,
                                    @RequestParam(required = false) TicketStatus status,
                                    @RequestParam(required = false) String cursor,
                                    @RequestParam(required = false) Integer limit) {
        return service.list(user, status, cursor, limit).map(TicketResponse::from);
    }

    @GetMapping("/{id}")
    TicketResponse get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return TicketResponse.from(service.get(user, id));
    }
}
