package com.smarthelpdesk.ticket.me;

import com.smarthelpdesk.ticket.auth.CurrentUser;
import com.smarthelpdesk.ticket.common.ResourceNotFoundException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Customers and staff may both call it; it only ever describes the caller. */
@RestController
@RequestMapping("/api/v1/me")
class MeController {

    private final MeRepository me;

    MeController(MeRepository me) {
        this.me = me;
    }

    @GetMapping
    MeResponse me(@AuthenticationPrincipal CurrentUser user) {
        return me.findByUserAndTenant(user.userId(), user.tenantId())
                .orElseThrow(() -> new ResourceNotFoundException("PROFILE_NOT_FOUND", "Profile not found"));
    }
}
