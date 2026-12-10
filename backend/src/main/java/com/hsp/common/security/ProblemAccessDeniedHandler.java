package com.hsp.common.security;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.ProblemFactory;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** 403 as problem+json (AC-5.1). */
@Component
public class ProblemAccessDeniedHandler implements AccessDeniedHandler {

    private final ProblemFactory problems;

    public ProblemAccessDeniedHandler(ProblemFactory problems) {
        this.problems = problems;
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, AccessDeniedException ex)
            throws IOException {
        problems.write(response, problems.create(ErrorCode.FORBIDDEN, request));
    }
}
