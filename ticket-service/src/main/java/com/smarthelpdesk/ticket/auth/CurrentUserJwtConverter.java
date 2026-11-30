package com.smarthelpdesk.ticket.auth;

import java.util.UUID;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * Runs after the JWT signature, expiry, issuer and audience were verified. Turns the claims into a
 * {@link CurrentUser}. A validly signed token that lacks the claims we need (for example one issued
 * before the user had a profile, so the access-token hook added nothing) is rejected with 401.
 */
public class CurrentUserJwtConverter implements Converter<Jwt, CurrentUserAuthentication> {

    @Override
    public CurrentUserAuthentication convert(Jwt jwt) {
        UUID userId = uuidClaim(jwt.getSubject(), "sub");
        UUID tenantId = uuidClaim(jwt.getClaimAsString("tenant_id"), "tenant_id");
        UserType userType = UserType.fromClaim(jwt.getClaimAsString("user_type"));
        if (userType == null) {
            throw invalid("user_type");
        }
        return new CurrentUserAuthentication(new CurrentUser(userId, tenantId, userType), jwt);
    }

    private static UUID uuidClaim(String value, String claim) {
        if (value == null) {
            throw invalid(claim);
        }
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException e) {
            throw invalid(claim);
        }
    }

    // InvalidBearerTokenException is an AuthenticationException, so the security filter answers 401.
    private static InvalidBearerTokenException invalid(String claim) {
        return new InvalidBearerTokenException("Token has a missing or invalid claim: " + claim);
    }
}
