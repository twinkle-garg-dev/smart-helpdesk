package com.smarthelpdesk.ticket.auth;

import java.util.Map;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * TEST-ONLY endpoints (this class lives in src/test, so it never ships). They give the security tests
 * something to call before the real ticket endpoints exist in Part 3.
 */
@RestController
@RequestMapping("/api/v1/_test")
class SecurityProbeController {

    @GetMapping("/whoami")
    Map<String, String> whoami(@AuthenticationPrincipal CurrentUser user) {
        return describe(user);
    }

    @GetMapping("/customer-only")
    Map<String, String> customerOnly(@AuthenticationPrincipal CurrentUser user) {
        Permissions.requireCustomer(user);
        return describe(user);
    }

    /** Takes a body on purpose: identity must still come from the token, never from the body. */
    @PostMapping("/echo")
    Map<String, String> echo(@AuthenticationPrincipal CurrentUser user, @RequestBody Map<String, Object> body) {
        return describe(user);
    }

    private static Map<String, String> describe(CurrentUser user) {
        return Map.of(
                "user_id", user.userId().toString(),
                "tenant_id", user.tenantId().toString(),
                "user_type", user.userType().name());
    }
}
