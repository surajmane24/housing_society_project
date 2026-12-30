package com.hsp.common.security;

import com.hsp.common.error.ProblemFactory;
import com.hsp.common.limit.CallerPlaces;
import com.hsp.common.web.CallerPlacesFilter;
import com.hsp.common.web.JsonLimitProperties;
import java.time.Clock;
import java.util.UUID;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.CorsFilter;

/**
 * Security baseline (BR-14): stateless, default-deny. Only {@code hsp.security.public-paths} and the POST paths of
 * {@link PublicApi} are open; everything else needs a valid access token. The token holds only the person and the
 * session; roles and status are read from the database for every request (ADR-006, BR-9).
 *
 * <p>Basic auth and form login are off. CSRF is off because the API acts only on a bearer token; the one call that
 * acts on a cookie ({@code /auth/refresh}) checks the {@code Origin} header itself (ADR-006 section 7).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain apiSecurityFilterChain(HttpSecurity http, HspSecurityProperties props,
            ProblemAuthenticationEntryPoint entryPoint, ProblemAccessDeniedHandler deniedHandler,
            JwtDecoder jwtDecoder, AccessTokenAuthenticator authenticator,
            CallerPlaces places, NetworkHasher hasher, Clock clock, ProblemFactory problems, JsonLimitProperties json) {
        RequestMatcher publicPost = publicPostMatcher();
        DefaultBearerTokenResolver defaultResolver = new DefaultBearerTokenResolver();
        // A stale or damaged Authorization header must not break a public call (trap 5): the public paths ignore it.
        BearerTokenResolver resolver = request -> publicPost.matches(request) ? null : defaultResolver.resolve(request);
        http.csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint).accessDeniedHandler(deniedHandler))
                .oauth2ResourceServer(o -> o
                        .bearerTokenResolver(resolver)
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler)
                        .jwt(j -> j.decoder(jwtDecoder).jwtAuthenticationConverter(jwt -> authenticate(jwt, authenticator))))
                // before the login check, which reads the database (ADR-019); after CORS, so that the web app can read a refusal
                .addFilterAfter(new CallerPlacesFilter(places, resolver, jwtDecoder, hasher, clock, problems, json), CorsFilter.class)
                .addFilterAfter(new SocietyContextFilter(), BearerTokenAuthenticationFilter.class)
                .authorizeHttpRequests(a -> {
                    if (!props.publicPaths().isEmpty()) {
                        a.requestMatchers(props.publicPaths().toArray(String[]::new)).permitAll();
                    }
                    a.requestMatchers(HttpMethod.POST, PublicApi.POST_PATHS.toArray(String[]::new)).permitAll();
                    a.anyRequest().authenticated();
                });
        return http.build();
    }

    private static RequestMatcher publicPostMatcher() {
        return request -> HttpMethod.POST.matches(request.getMethod())
                && PublicApi.POST_PATHS.contains(request.getRequestURI());
    }

    private static HspAuthentication authenticate(Jwt jwt, AccessTokenAuthenticator authenticator) {
        try {
            UUID personId = UUID.fromString(jwt.getSubject());
            UUID sessionId = UUID.fromString(jwt.getClaimAsString("sid"));
            return authenticator.authenticate(personId, sessionId).map(HspAuthentication::new)
                    .orElseThrow(() -> new BadCredentialsException("Session is not valid"));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new BadCredentialsException("Token has no valid subject or session");
        }
    }
}
