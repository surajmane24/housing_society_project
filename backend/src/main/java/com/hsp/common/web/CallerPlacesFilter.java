package com.hsp.common.web;

import com.hsp.common.error.HspException;
import com.hsp.common.error.ProblemFactory;
import com.hsp.common.limit.CallerPlaces;
import com.hsp.common.limit.CallerPlaces.Caller;
import com.hsp.common.limit.CallerPlaces.Kind;
import com.hsp.common.limit.PersonPlaces.Place;
import com.hsp.common.security.NetworkHasher;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpHeaders;
import org.springframework.http.server.PathContainer;
import org.springframework.http.server.PathContainer.PathSegment;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Takes a place of the caller for each request and gives it back when the request has really ended (B-107, B-120, ADR-019; {@link CallerPlaces}). It stands BEFORE
 * the login check, because that one reads the database. So it knows only what the token says: the person of a token with a valid signature and time. No right
 * follows from it; the login check decides as before. Every other request counts for its network address, as the limits of ADR-006 see it, so nobody can use up
 * the places of a person without a token of his.
 *
 * <p>The token of a session that has ended still has a valid signature for some minutes, and only the database knows. So the filter remembers the sessions that
 * the login check refused: from then on they count for the network address too.
 *
 * <p>It must not read a parameter of a form: the server would read the whole body first. Not a Spring bean on purpose, like {@code SocietyContextFilter}.
 */
public class CallerPlacesFilter extends OncePerRequestFilter {

    /** An address that gives out a stored file ends in one of these and the id of the file (ADR-019, rule 4 of the ratification). */
    private static final Set<String> STORED_FILES = Set.of("files", "photos");

    private final CallerPlaces places;
    /** Sessions the login check refused, with the end of their token; it can only be a session that once was real. */
    private final ConcurrentHashMap<UUID, Instant> endedSessions = new ConcurrentHashMap<>();
    private final BearerTokenResolver tokens;
    private final JwtDecoder decoder;
    private final ProblemFactory problems;
    private final List<PathPattern> largePaths;
    private final NetworkHasher hasher;
    private final Clock clock;

    public CallerPlacesFilter(CallerPlaces places, BearerTokenResolver tokens, JwtDecoder decoder, NetworkHasher hasher, Clock clock, ProblemFactory problems,
            JsonLimitProperties json) {
        this.hasher = hasher;
        this.clock = clock;
        this.places = places;
        this.tokens = tokens;
        this.decoder = decoder;
        this.problems = problems;
        this.largePaths = json.jsonLargePaths().stream().map(PathPatternParser.defaultInstance::parse).toList();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        Optional<Token> token = tokenOf(request);
        // without a login every request ends with the login check, so none is a file
        Kind kind = token.isPresent() ? kindOf(request) : Kind.ORDINARY;
        Caller caller = token.map(Token::caller).orElseGet(() -> Caller.address(hasher.networkHash(request.getRemoteAddr())));
        Place place;
        try {
            place = places.take(kind, caller);
        } catch (HspException refused) {
            problems.write(response, request, refused);
            response.flushBuffer(); // else the server first waits for the rest of a refused body
            return;
        }
        try {
            chain.doFilter(request, response);
            if (response.getStatus() == HttpServletResponse.SC_UNAUTHORIZED) {
                token.ifPresent(this::remember);
            }
        } finally {
            giveBackAtTheEnd(request, place);
        }
    }

    private Kind kindOf(HttpServletRequest request) {
        PathContainer path = ServletRequestPathUtils.parse(request).pathWithinApplication();
        String method = request.getMethod();
        if (RequestBodyLimitFilter.isUpload(request) || hasBody(request) && largePaths.stream().anyMatch(p -> p.matches(path))) {
            return Kind.UPLOAD;
        }
        return ("GET".equals(method) || "HEAD".equals(method)) && isStoredFile(path) ? Kind.DOWNLOAD : Kind.ORDINARY;
    }

    private static boolean hasBody(HttpServletRequest request) {
        return request.getContentLengthLong() > 0 || request.getHeader(HttpHeaders.TRANSFER_ENCODING) != null;
    }

    private static boolean isStoredFile(PathContainer path) {
        List<String> segments = path.elements().stream().filter(PathSegment.class::isInstance).map(e -> ((PathSegment) e).valueToMatch()).toList();
        return segments.size() > 2 && STORED_FILES.contains(segments.get(segments.size() - 2));
    }

    private record Token(Caller caller, Instant end) {}

    private void remember(Token token) {
        Instant now = clock.instant();
        endedSessions.values().removeIf(end -> !end.isAfter(now));
        endedSessions.put(token.caller().session(), token.end());
    }

    /** Without the database. Empty: no token, a damaged one, one of another key, one that has expired, or one of a session that is known to have ended. */
    private Optional<Token> tokenOf(HttpServletRequest request) {
        try {
            String token = tokens.resolve(request);
            if (token == null) {
                return Optional.empty();
            }
            Jwt jwt = decoder.decode(token);
            UUID session = UUID.fromString(jwt.getClaimAsString("sid"));
            return endedSessions.containsKey(session) ? Optional.empty()
                    : Optional.of(new Token(Caller.person(UUID.fromString(jwt.getSubject()), session), jwt.getExpiresAt()));
        } catch (OAuth2AuthenticationException | JwtException | IllegalArgumentException | NullPointerException e) {
            return Optional.empty();
        }
    }

    /** An answer that another thread goes on writing keeps its place until that has ended, also when the caller is gone. */
    private static void giveBackAtTheEnd(HttpServletRequest request, Place place) {
        if (request.isAsyncStarted()) {
            try {
                request.getAsyncContext().addListener(new GiveBack(place));
                return;
            } catch (IllegalStateException e) {
                // it ended in this moment
            }
        }
        place.close();
    }

    /** The server calls {@code onComplete} after every end: the answer, a time-out, an error and a broken connection. */
    private record GiveBack(Place place) implements AsyncListener {

        @Override
        public void onComplete(AsyncEvent event) {
            place.close();
        }

        @Override
        public void onTimeout(AsyncEvent event) {
            // onComplete follows
        }

        @Override
        public void onError(AsyncEvent event) {
            // onComplete follows
        }

        @Override
        public void onStartAsync(AsyncEvent event) {
            event.getAsyncContext().addListener(this); // a second round forgets the listeners of the first
        }
    }
}
