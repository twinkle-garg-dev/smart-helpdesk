package com.smarthelpdesk.ticket.auth;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Spring Security's view of a logged-in request: the principal is our {@link CurrentUser}. */
public final class CurrentUserAuthentication extends AbstractAuthenticationToken {

    private final CurrentUser user;
    private final Jwt jwt;

    public CurrentUserAuthentication(CurrentUser user, Jwt jwt) {
        super(List.of(new SimpleGrantedAuthority("ROLE_" + user.userType().name())));
        this.user = user;
        this.jwt = jwt;
        setAuthenticated(true);
    }

    @Override
    public Object getPrincipal() {
        return user;
    }

    @Override
    public Object getCredentials() {
        return jwt;
    }
}
