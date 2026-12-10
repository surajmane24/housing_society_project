package com.hsp.common.testsupport;

import com.hsp.common.tenancy.SocietyContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/** Test classpath only: stands in for the JWT filter of F-002 by reading the society from {@code X-Test-Society}. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
public class TestSocietyHeaderFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Test-Society";

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String value = request.getHeader(HEADER);
        // MockMvc runs on the test's own thread, so put back whatever the test had set.
        UUID previous = SocietyContext.current();
        SocietyContext.set(value == null ? null : UUID.fromString(value));
        try {
            chain.doFilter(request, response);
        } finally {
            SocietyContext.set(previous);
        }
    }
}
