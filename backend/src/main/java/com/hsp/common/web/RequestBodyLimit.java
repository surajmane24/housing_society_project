package com.hsp.common.web;

/**
 * The largest request body of some paths (F-007 design 5.4, B-051). A feature declares one as a {@code @Bean}; {@link RequestBodyLimitFilter}
 * applies it before anything reads the body. When several limits match a path, the smallest wins, also against the general one (B-004). Not for multipart paths: those have the
 * limits of {@code spring.servlet.multipart}.
 *
 * @param pathPattern a Spring MVC path pattern, e.g. {@code /api/v1/expenses/**}
 * @param maxBytes    the most bytes of a body that is still accepted
 */
public record RequestBodyLimit(String pathPattern, long maxBytes) {

    public RequestBodyLimit {
        if (pathPattern == null || !pathPattern.startsWith("/")) {
            throw new IllegalArgumentException("pathPattern must start with /");
        }
        if (maxBytes < 1) {
            throw new IllegalArgumentException("maxBytes must be at least 1");
        }
    }
}
