package com.hsp.common.web;

import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

/**
 * Allow-list CORS for the web app (native mobile is not subject to CORS). Exposes {@code X-Request-Id} and {@code Content-Disposition} (the file name of a download).
 * Cookies are allowed only for {@code /api/v1/auth/**}, where the renewal cookie lives (ADR-006); every other path
 * answers without {@code Access-Control-Allow-Credentials}. The first match wins, so the auth paths come first (trap 6).
 */
@Configuration
public class CorsConfig {

    static final String AUTH_PATHS = "/api/v1/auth/**";

    @Bean
    CorsConfigurationSource corsConfigurationSource(HspCorsProperties props) {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration(AUTH_PATHS, configuration(props, true));
        source.registerCorsConfiguration("/**", configuration(props, false));
        return source;
    }

    private static CorsConfiguration configuration(HspCorsProperties props, boolean credentials) {
        CorsConfiguration cfg = new CorsConfiguration();
        cfg.setAllowedOrigins(props.allowedOrigins());
        cfg.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        cfg.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Accept-Language",
                RequestIdFilter.HEADER, "Idempotency-Key"));
        cfg.setExposedHeaders(List.of(RequestIdFilter.HEADER, "Content-Disposition")); // the web app reads the file name of a download
        cfg.setAllowCredentials(credentials ? Boolean.TRUE : null);
        cfg.setMaxAge(3600L);
        return cfg;
    }
}
