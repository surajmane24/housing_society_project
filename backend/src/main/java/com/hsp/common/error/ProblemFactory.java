package com.hsp.common.error;

import com.hsp.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.LocaleResolver;
import tools.jackson.databind.json.JsonMapper;

/**
 * The single place that builds an RFC 7807 problem body (AC-5.1): {@code type, title, status, detail, instance}
 * plus {@code code}, {@code requestId} and optional {@code fieldErrors}. Title and detail come from the message keys
 * {@code error.<CODE>.title / .detail}, in the language of the request (AC-5.5).
 */
@Component
public class ProblemFactory {

    private final MessageSource messages;
    private final LocaleResolver localeResolver;
    private final JsonMapper jsonMapper;

    public ProblemFactory(MessageSource messages, LocaleResolver localeResolver, JsonMapper jsonMapper) {
        this.messages = messages;
        this.localeResolver = localeResolver;
        this.jsonMapper = jsonMapper;
    }

    public String message(String key, HttpServletRequest request, Object... args) {
        return messages.getMessage(key, args, key, localeOf(request));
    }

    public Locale localeOf(HttpServletRequest request) {
        return localeResolver.resolveLocale(request);
    }

    public ProblemDetail create(ErrorCode code, HttpServletRequest request, List<FieldErrorDto> fieldErrors,
            Object... detailArgs) {
        return create(code, null, request, fieldErrors, detailArgs);
    }

    /** @param detailKey message key for the detail text, or null for the code's default */
    public ProblemDetail create(ErrorCode code, String detailKey, HttpServletRequest request,
            List<FieldErrorDto> fieldErrors, Object... detailArgs) {
        Locale locale = localeOf(request);
        ProblemDetail problem = ProblemDetail.forStatus(code.status());
        problem.setType(URI.create(code.type()));
        problem.setTitle(messages.getMessage(code.titleKey(), null, code.name(), locale));
        problem.setDetail(messages.getMessage(detailKey != null ? detailKey : code.detailKey(), detailArgs, code.name(), locale));
        problem.setInstance(instanceOf(request));
        problem.setProperty("code", code.name());
        problem.setProperty("requestId", RequestIdFilter.currentId());
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            problem.setProperty("fieldErrors", fieldErrors);
        }
        return problem;
    }

    public ProblemDetail create(ErrorCode code, HttpServletRequest request) {
        return create(code, null, request, null);
    }

    /** The answer to one of our own errors: its text, its properties, and {@code Retry-After} when it says when to try again. */
    public void write(HttpServletResponse response, HttpServletRequest request, HspException refusal) throws IOException {
        ProblemDetail problem = create(refusal.code(), refusal.detailKey(), request, null, refusal.detailArgs());
        refusal.properties().forEach(problem::setProperty);
        if (refusal.properties().get("retryAfterSeconds") instanceof Number seconds) {
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(seconds.longValue()));
        }
        write(response, problem);
    }

    /** Writes the problem for code that runs outside Spring MVC (security filters). */
    public void write(HttpServletResponse response, ProblemDetail problem) throws IOException {
        response.setStatus(problem.getStatus());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        jsonMapper.writeValue(response.getOutputStream(), problem);
    }

    private static URI instanceOf(HttpServletRequest request) {
        try {
            return URI.create(request.getRequestURI());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
