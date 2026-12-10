package com.hsp.common.security;

import java.util.stream.Collectors;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;

/** The authentication of a logged-in person. The authorities are the permission names (e.g. {@code PEOPLE_VIEW}). */
public class HspAuthentication extends AbstractAuthenticationToken {

    private final transient CurrentUser user;

    public HspAuthentication(CurrentUser user) {
        super(user.permissions().stream().map(p -> new SimpleGrantedAuthority(p.name())).collect(Collectors.toList()));
        this.user = user;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public CurrentUser getPrincipal() {
        return user;
    }

    @Override
    public String getName() {
        return user.personId().toString();
    }
}
