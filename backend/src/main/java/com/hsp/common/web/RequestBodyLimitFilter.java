package com.hsp.common.web;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.error.ProblemFactory;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.OptionalLong;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.PathContainer;
import org.springframework.stereotype.Component;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.DefaultCorsProcessor;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ServletRequestPathUtils;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

/**
 * Refuses a request body that is larger than the {@link RequestBodyLimit} of its path (F-007 design 5.4, AC-9.7, B-051): with a
 * {@code Content-Length} at once, before the login check and before one byte is read; without a length (chunked) the bytes are counted and
 * the reading stops at the limit. The answer is 413 {@code FILE_TOO_LARGE}. Runs right after {@link RequestIdFilter}, so the answer has a
 * request id, and adds the CORS headers itself (the security chain that normally adds them has not run yet), so the web app can read it.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class RequestBodyLimitFilter extends OncePerRequestFilter {

    private record Limit(PathPattern pattern, long maxBytes) {}

    private final List<Limit> limits;
    private final ProblemFactory problems;
    private final CorsConfigurationSource cors;

    public RequestBodyLimitFilter(ObjectProvider<RequestBodyLimit> limits, ProblemFactory problems, CorsConfigurationSource corsConfigurationSource) {
        this.limits = limits.stream().map(l -> new Limit(PathPatternParser.defaultInstance.parse(l.pathPattern()), l.maxBytes())).toList();
        this.problems = problems;
        this.cors = corsConfigurationSource;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain) throws ServletException, IOException {
        OptionalLong limit = limitOf(request);
        if (limit.isEmpty()) {
            chain.doFilter(request, response);
        } else if (request.getContentLengthLong() > limit.getAsLong()) {
            CorsConfiguration configuration = cors.getCorsConfiguration(request);
            if (new DefaultCorsProcessor().processRequest(configuration, request, response)) {
                problems.write(response, problems.create(ErrorCode.FILE_TOO_LARGE, request));
            }
        } else {
            chain.doFilter(new CountedRequest(request, limit.getAsLong()), response);
        }
    }

    /** The decoded path is matched, like Spring MVC does, so {@code /api/v1/%65xpenses} has the same limit. */
    private OptionalLong limitOf(HttpServletRequest request) {
        if (limits.isEmpty()) {
            return OptionalLong.empty();
        }
        PathContainer path = ServletRequestPathUtils.parse(request).pathWithinApplication();
        return limits.stream().filter(l -> l.pattern().matches(path)).mapToLong(Limit::maxBytes).min();
    }

    /** The body, cut at the limit: the first byte over it ends the reading with 413. */
    private static final class CountedRequest extends HttpServletRequestWrapper {

        private final long max;
        private ServletInputStream stream;

        CountedRequest(HttpServletRequest request, long max) {
            super(request);
            this.max = max;
        }

        @Override
        public ServletInputStream getInputStream() throws IOException {
            if (stream == null) {
                stream = new CountedStream(super.getInputStream(), max);
            }
            return stream;
        }

        @Override
        public BufferedReader getReader() throws IOException {
            String encoding = getCharacterEncoding();
            return new BufferedReader(new InputStreamReader(getInputStream(), encoding == null ? StandardCharsets.UTF_8.name() : encoding));
        }
    }

    private static final class CountedStream extends ServletInputStream {

        private final ServletInputStream in;
        private long left;

        CountedStream(ServletInputStream in, long max) {
            this.in = in;
            this.left = max;
        }

        @Override
        public int read() throws IOException {
            int b = in.read();
            if (b >= 0) {
                count(1);
            }
            return b;
        }

        @Override
        public int read(byte[] target, int offset, int length) throws IOException {
            int n = in.read(target, offset, length);
            if (n > 0) {
                count(n);
            }
            return n;
        }

        private void count(int n) {
            left -= n;
            if (left < 0) {
                throw new HspException(ErrorCode.FILE_TOO_LARGE, "The request body is larger than the limit of this path");
            }
        }

        @Override
        public boolean isFinished() {
            return in.isFinished();
        }

        @Override
        public boolean isReady() {
            return in.isReady();
        }

        @Override
        public void setReadListener(ReadListener listener) {
            in.setReadListener(listener);
        }
    }
}
