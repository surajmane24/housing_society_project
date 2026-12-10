package com.hsp.common.web;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code hsp.cors.allowed-origins} (env {@code HSP_CORS_ALLOWED_ORIGINS}, comma separated). */
@ConfigurationProperties("hsp.cors")
public record HspCorsProperties(List<String> allowedOrigins) {
    public HspCorsProperties {
        allowedOrigins = allowedOrigins == null ? List.of() : List.copyOf(allowedOrigins);
    }
}
