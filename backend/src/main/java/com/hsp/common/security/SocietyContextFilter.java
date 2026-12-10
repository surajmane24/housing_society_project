package com.hsp.common.security;

import com.hsp.common.tenancy.SocietyContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Puts the society of the logged-in person into the {@link SocietyContext} for the rest of the request and puts the
 * previous value back in {@code finally} (ADR-005). When nobody is logged in it leaves the context alone.
 *
 * <p>Not a Spring bean on purpose: as a bean Boot would register it a second time outside the security chain.
 * {@link SecurityConfig} creates it with {@code new}.
 */
public class SocietyContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof CurrentUser user)) {
            chain.doFilter(request, response);
            return;
        }
        UUID previous = SocietyContext.current();
        SocietyContext.set(user.societyId());
        try {
            chain.doFilter(request, response);
        } finally {
            if (previous == null) {
                SocietyContext.clear();
            } else {
                SocietyContext.set(previous);
            }
        }
    }
}
