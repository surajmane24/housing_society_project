package com.hsp.common.error;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.FieldError;
import org.springframework.validation.ObjectError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * The one place where exceptions become responses (AC-5.1 to AC-5.3): problem+json with a stable {@code code},
 * the request id and, for validation, one entry per field. Never leaks stack traces, SQL or class names.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ProblemFactory problems;

    public GlobalExceptionHandler(ProblemFactory problems) {
        this.problems = problems;
    }

    // ---- our own exceptions -------------------------------------------------------------------------------

    @ExceptionHandler(HspException.class)
    ResponseEntity<Object> handleHsp(HspException ex, HttpServletRequest request) {
        if (ex.code().status().is5xxServerError()) {
            log.error("Server-side application error code={}", ex.code(), ex);
        } else {
            log.debug("Application error code={} message={}", ex.code(), ex.getMessage());
        }
        try {
            ex.afterRollback();
        } catch (RuntimeException e) {
            log.error("The record of a refusal could not be written code={} ({})", ex.code(), e.getClass().getSimpleName()); // the answer stays the refusal
        }
        List<FieldErrorDto> fields = ex.violations().stream()
                .map(v -> new FieldErrorDto(v.field(), v.messageKey(), filled(problems.message(v.messageKey(), request), v.params())))
                .toList();
        ProblemDetail problem = problems.create(ex.code(), ex.detailKey(), request, fields, ex.detailArgs());
        ex.properties().forEach(problem::setProperty);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(problem.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (ex.properties().get("retryAfterSeconds") instanceof Number seconds) {
            builder.header(HttpHeaders.RETRY_AFTER, String.valueOf(seconds.longValue()));
        }
        return builder.body(problem);
    }

    @ExceptionHandler(OptimisticLockingFailureException.class)
    ResponseEntity<Object> handleOptimisticLock(OptimisticLockingFailureException ex, HttpServletRequest request) {
        return respond(problems.create(ErrorCode.CONCURRENT_MODIFICATION, request));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Object> handleIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        // SEC-28: only the name of the constraint is logged, never the database's text (it names the value)
        String constraint = constraintNameOf(ex);
        log.warn("Data integrity violation constraint={}", constraint == null ? "unknown" : constraint);
        var known = ConstraintErrors.lookup(constraint);
        if (known.isPresent()) {
            ConstraintErrors mapped = known.get();
            List<FieldErrorDto> fields = mapped.field() == null ? List.of()
                    : List.of(new FieldErrorDto(mapped.field(), mapped.messageKey(), problems.message(mapped.messageKey(), request)));
            return respond(problems.create(mapped.code(), request, fields));
        }
        return respond(problems.create(ErrorCode.CONFLICT, request));
    }

    /** A rule that the database checks at the commit does not pass through Hibernate; the name is all that is taken from the text of the database. */
    private static final Pattern CONSTRAINT_IN_TEXT = Pattern.compile("violates \\w+(?: \\w+)? constraint \"([a-z0-9_]{1,63})\"");

    /** The constraint name Hibernate found, looking through the causes, or the one a refused commit names; null when there is none. */
    static String constraintNameOf(Throwable ex) {
        for (Throwable t = ex; t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof org.hibernate.exception.ConstraintViolationException cve && cve.getConstraintName() != null) {
                return cve.getConstraintName();
            }
        }
        String text = NestedExceptionUtils.getMostSpecificCause(ex).getMessage();
        Matcher name = CONSTRAINT_IN_TEXT.matcher(text == null ? "" : text);
        return name.find() ? name.group(1) : null;
    }

    @ExceptionHandler(AccessDeniedException.class)
    ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
        boolean anonymous = SecurityContextHolder.getContext().getAuthentication() == null
                || SecurityContextHolder.getContext().getAuthentication() instanceof AnonymousAuthenticationToken;
        return respond(problems.create(anonymous ? ErrorCode.UNAUTHORIZED : ErrorCode.FORBIDDEN, request));
    }

    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<Object> handleAuthentication(AuthenticationException ex, HttpServletRequest request) {
        return respond(problems.create(ErrorCode.UNAUTHORIZED, request));
    }

    @ExceptionHandler(ConstraintViolationException.class)
    ResponseEntity<Object> handleConstraintViolation(ConstraintViolationException ex, HttpServletRequest request) {
        List<FieldErrorDto> fields = new ArrayList<>();
        for (ConstraintViolation<?> v : ex.getConstraintViolations()) {
            String path = v.getPropertyPath().toString();
            fields.add(new FieldErrorDto(path.substring(path.lastIndexOf('.') + 1),
                    keyOf(v.getMessageTemplate()), v.getMessage()));
        }
        return respond(validation(request, fields));
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    ResponseEntity<Object> handleTypeMismatch(MethodArgumentTypeMismatchException ex, HttpServletRequest request) {
        FieldErrorDto field = new FieldErrorDto(ex.getName(), "validation.invalid", problems.message("validation.invalid", request));
        return respond(validation(request, List.of(field)));
    }

    /** Last resort (AC-5.3): full detail goes to the log with the request id, the client gets a generic body. */
    @ExceptionHandler(Exception.class)
    ResponseEntity<Object> handleAny(Exception ex, HttpServletRequest request) {
        java.util.Optional<String> refusedTable = com.hsp.common.tenancy.DatabaseRefusal.tableOf(ex);
        if (refusedTable.isPresent()) {
            // F-024 (ADR-012 D-10): a policy or privilege refusal is a bug, never the client's doing. One line with the table (the
            // request id comes from the MDC), without the database text, which could carry a value.
            log.error("Database refused a statement (privilege or row-level security) table={} on {} {}", refusedTable.get(),
                    request.getMethod(), request.getRequestURI());
        } else {
            log.error("Unhandled exception on {} {}", request.getMethod(), request.getRequestURI(), ex);
        }
        return respond(problems.create(ErrorCode.INTERNAL_ERROR, request));
    }

    // ---- Spring MVC exceptions ----------------------------------------------------------------------------

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        List<FieldErrorDto> fields = new ArrayList<>();
        for (ObjectError e : ex.getBindingResult().getAllErrors()) {
            fields.add(toDto(e instanceof FieldError fe ? fe.getField() : "", e));
        }
        return respond(validation(servlet(webRequest), fields));
    }

    /**
     * A number that cannot be read is a 400 on ITS FIELD, like every other bad value: a decimal with an exponent such as "1e2" or text (BR-7, F-005
     * BUG-2), and a whole number that is none, such as 3.5 (B-046). Every other unreadable body stays the generic 400.
     */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(org.springframework.http.converter.HttpMessageNotReadableException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        if (ex.getCause() instanceof tools.jackson.databind.exc.InvalidFormatException ife && numberKey(ife.getTargetType()) != null && !ife.getPath().isEmpty()) {
            String key = withCommas(ife) ? "validation.amountCommas" : numberKey(ife.getTargetType());
            HttpServletRequest request = servlet(webRequest);
            return respond(validation(request, List.of(new FieldErrorDto(pathOf(ife), key, problems.message(key, request)))));
        }
        FieldErrorDto tooLong = textTooLong(ex, webRequest);
        if (tooLong != null) {
            return respond(validation(servlet(webRequest), List.of(tooLong)));
        }
        return super.handleHttpMessageNotReadable(ex, headers, status, webRequest);
    }

    /** B-004: the reader stopped at a text that is longer than any text HSP takes ({@code hsp.web.json-max-string}). Null for every other reason. */
    private FieldErrorDto textTooLong(Exception ex, WebRequest webRequest) {
        for (Throwable t = ex.getCause(); t != null; t = t.getCause() == t ? null : t.getCause()) {
            if (t instanceof tools.jackson.core.exc.StreamConstraintsException) {
                String path = ex.getCause() instanceof tools.jackson.core.JacksonException jackson ? pathOf(jackson) : "";
                return new FieldErrorDto(path, "validation.textTooLong", problems.message("validation.textTooLong", servlet(webRequest)));
            }
        }
        return null;
    }

    /** The field an error of the JSON reader is about, as {@code rows[2].owes}; empty when it names none. */
    private static String pathOf(tools.jackson.core.JacksonException ex) {
        StringBuilder path = new StringBuilder();
        for (tools.jackson.core.JacksonException.Reference r : ex.getPath()) {
            if (r.getPropertyName() != null) {
                path.append(path.length() == 0 ? "" : ".").append(r.getPropertyName());
            } else if (r.getIndex() >= 0) {
                path.append('[').append(r.getIndex()).append(']');
            }
        }
        return path.toString();
    }

    /** B-059: an amount as people write it, {@code 12,500.00}; the text says to leave the commas out. Only at a field that is called an amount. */
    private static boolean withCommas(tools.jackson.databind.exc.InvalidFormatException ife) {
        return ife.getTargetType() == java.math.BigDecimal.class && ife.getValue() instanceof String text && text.strip().matches("[0-9.,]*,[0-9.,]*")
                && pathOf(ife).endsWith("amount");
    }

    /** The text for a refused number of this type; null for every other type. */
    private static String numberKey(Class<?> type) {
        if (type == java.math.BigDecimal.class) {
            return "validation.money";
        }
        return type != null && com.hsp.common.json.StrictNumbersModule.TYPES.contains(type) ? "validation.invalid" : null;
    }

    @Override
    protected ResponseEntity<Object> handleHandlerMethodValidationException(HandlerMethodValidationException ex,
            HttpHeaders headers, HttpStatusCode status, WebRequest webRequest) {
        List<FieldErrorDto> fields = new ArrayList<>();
        ex.getParameterValidationResults().forEach(result -> {
            String param = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                String name = error instanceof FieldError fe ? fe.getField() : param;
                String template = null;
                try {
                    template = result.unwrap(error, ConstraintViolation.class).getMessageTemplate();
                } catch (RuntimeException notAConstraintViolation) {
                    // keep the generic key
                }
                fields.add(new FieldErrorDto(name == null ? "" : name, keyOf(template), error.getDefaultMessage()));
            }
        });
        return respond(validation(servlet(webRequest), fields));
    }

    /** Every other Spring MVC error (404 no handler, 405, 415, unreadable body ...) gets the same body shape. */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
            HttpStatusCode statusCode, WebRequest webRequest) {
        HttpServletRequest request = servlet(webRequest);
        HttpStatus status = HttpStatus.valueOf(statusCode.value());
        ErrorCode code = switch (status) {
            case NOT_FOUND -> ErrorCode.NOT_FOUND;
            case FORBIDDEN -> ErrorCode.FORBIDDEN;
            case UNAUTHORIZED -> ErrorCode.UNAUTHORIZED;
            case CONFLICT -> ErrorCode.CONFLICT;
            case CONTENT_TOO_LARGE -> ErrorCode.FILE_TOO_LARGE;
            default -> status.is5xxServerError() ? ErrorCode.INTERNAL_ERROR : ErrorCode.BAD_REQUEST;
        };
        if (code == ErrorCode.INTERNAL_ERROR) {
            log.error("Unhandled framework exception", ex);
        }
        ProblemDetail problem = problems.create(code, request);
        problem.setStatus(status.value());
        HttpHeaders merged = new HttpHeaders();
        if (headers != null) {
            merged.addAll(headers);
        }
        merged.setContentType(MediaType.APPLICATION_PROBLEM_JSON);
        return new ResponseEntity<>(problem, merged, status);
    }

    // ---- helpers ------------------------------------------------------------------------------------------

    private ProblemDetail validation(HttpServletRequest request, List<FieldErrorDto> fields) {
        return problems.create(ErrorCode.VALIDATION_FAILED, null, request, fields, fields.size());
    }

    private static ResponseEntity<Object> respond(ProblemDetail problem) {
        return ResponseEntity.status(problem.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(problem);
    }

    private static HttpServletRequest servlet(WebRequest request) {
        return ((ServletWebRequest) request).getRequest();
    }

    /** The key is the constraint's message template without braces, e.g. {@code {validation.required}}. */
    private static FieldErrorDto toDto(String field, MessageSourceResolvable error) {
        String template = null;
        if (error instanceof ObjectError oe && oe.contains(ConstraintViolation.class)) {
            template = oe.unwrap(ConstraintViolation.class).getMessageTemplate();
        }
        return new FieldErrorDto(field, keyOf(template), error.getDefaultMessage());
    }

    /** F-003/BUG-7: fills {@code {min}}, {@code {max}} ... in a text from messages.properties with the values of the violation. */
    static String filled(String message, java.util.Map<String, Object> params) {
        String result = message;
        for (var p : params.entrySet()) {
            result = result.replace("{" + p.getKey() + "}", String.valueOf(p.getValue()));
        }
        return result;
    }

    public static String keyOf(String template) {
        if (template == null || template.isBlank()) {
            return "validation.invalid";
        }
        return template.startsWith("{") && template.endsWith("}") ? template.substring(1, template.length() - 1) : "validation.invalid";
    }
}
