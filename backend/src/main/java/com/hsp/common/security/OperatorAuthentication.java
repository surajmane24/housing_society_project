package com.hsp.common.security;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;

/**
 * Stands for the platform operator who runs the set-up commands on the server (design 5.6). It has no authority; it
 * only makes the audit columns and the audit log say {@code operator} instead of {@code system}.
 */
public class OperatorAuthentication extends AbstractAuthenticationToken {

    public static final String NAME = "operator";

    public OperatorAuthentication() {
        super(List.of());
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public Object getPrincipal() {
        return NAME;
    }

    @Override
    public String getName() {
        return NAME;
    }
}
