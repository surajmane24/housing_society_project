package com.hsp.auth.controller;

import com.hsp.auth.dto.ClientType;
import com.hsp.auth.dto.LoginRequest;
import com.hsp.auth.dto.OtpRequest;
import com.hsp.auth.dto.OtpResponse;
import com.hsp.auth.dto.RefreshRequest;
import com.hsp.auth.dto.TokenResponse;
import com.hsp.auth.service.DeviceCookie;
import com.hsp.auth.service.LoginCodeService;
import com.hsp.auth.service.LoginCodeService.LoginOutcome;
import com.hsp.auth.service.RefreshCookie;
import com.hsp.auth.service.SessionService;
import com.hsp.auth.service.SessionService.RenewalOutcome;
import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.error.ProblemFactory;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.web.HspCorsProperties;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.Cookie;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.prepost.PreAuthorize;
import java.util.Map;
import com.hsp.auth.service.SessionService.IssuedSession;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.PublicEndpoint;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Login: ask for a code, enter it, renew, log out (design 3.1). */
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final LoginCodeService codes;
    private final RefreshCookie cookie;
    private final DeviceCookie deviceCookie;
    private final SessionService sessions;
    private final AuditLog audit;
    private final ProblemFactory problems;
    private final HspCorsProperties cors;

    public AuthController(LoginCodeService codes, RefreshCookie cookie, DeviceCookie deviceCookie, SessionService sessions, AuditLog audit,
            ProblemFactory problems, HspCorsProperties cors) {
        this.codes = codes;
        this.cookie = cookie;
        this.deviceCookie = deviceCookie;
        this.sessions = sessions;
        this.audit = audit;
        this.problems = problems;
        this.cors = cors;
    }

    /**
     * The caller address is the direct connection only; {@code X-Forwarded-For} is not trusted (design 7). The marks of the device come in the cookie
     * (web) or in the body (phone).
     */
    @PostMapping("/otp")
    @PublicEndpoint
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OtpResponse requestCode(@Valid @RequestBody OtpRequest request, HttpServletRequest http) {
        String cookieMark = deviceMarkOfOurWebApp(http);
        return codes.requestCode(MobileNumber.of(request.mobile()), http.getRemoteAddr(), cookieMark == null ? request.deviceMark() : cookieMark);
    }

    @PostMapping("/login")
    @PublicEndpoint
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest http) {
        LoginOutcome outcome = codes.login(request.codeRequestId(), MobileNumber.of(request.mobile()), request.code(), request.client(),
                http.getRemoteAddr(), request.client() == ClientType.WEB ? deviceMarkOfOurWebApp(http) : request.deviceMark());
        // Thrown here, after the transaction ended, so the attempt counter stays counted (trap 1)
        if (outcome instanceof LoginOutcome.Incorrect incorrect) {
            throw new HspException(ErrorCode.OTP_INCORRECT, "Wrong code").with("triesLeft", incorrect.triesLeft());
        }
        if (outcome instanceof LoginOutcome.TooManyWrongCodes tooMany) {
            throw new HspException(ErrorCode.TOO_MANY_WRONG_CODES, "Wrong-code limit of an address reached")
                    .with("retryAfterSeconds", tooMany.retryAfterSeconds());
        }
        if (!(outcome instanceof LoginOutcome.Success success)) {
            throw new HspException(ErrorCode.OTP_NOT_VALID, "Code not valid");
        }
        return tokens(success.session(), success.deviceMark());
    }

    /** The cookie counts only for a call of our own web app, like the renewal cookie (design 5.9). */
    private String deviceMarkOfOurWebApp(HttpServletRequest http) {
        Cookie mark = findCookie(http, DeviceCookie.NAME);
        return mark != null && fromOurWebApp(http) ? mark.getValue() : null;
    }

    private boolean fromOurWebApp(HttpServletRequest http) {
        String origin = http.getHeader(HttpHeaders.ORIGIN);
        return origin != null && cors.allowedOrigins().contains(origin);
    }

    /**
     * Renews the session. Web: the cookie, an empty body, and an {@code Origin} header from the allow-list (the one
     * call that acts on a cookie, ADR-006 section 7). Mobile: {@code {refreshToken}} in the body. Every refusal is the same
     * 401, and on web it clears the cookie.
     */
    @PostMapping("/refresh")
    @PublicEndpoint
    @ApiResponse(responseCode = "200", content = @Content(schema = @Schema(implementation = TokenResponse.class)))
    public ResponseEntity<?> refresh(@RequestBody(required = false) RefreshRequest body, HttpServletRequest http) {
        Cookie webCookie = findCookie(http, RefreshCookie.NAME);
        if (webCookie != null) {
            if (!fromOurWebApp(http)) {
                return problem(ErrorCode.FORBIDDEN, http, false);
            }
            return answer(sessions.renew(webCookie.getValue(), ClientType.WEB), http, true);
        }
        if (body != null && body.refreshToken() != null && !body.refreshToken().isBlank()) {
            return answer(sessions.renew(body.refreshToken(), ClientType.MOBILE), http, false);
        }
        return problem(ErrorCode.UNAUTHORIZED, http, false);
    }

    @PostMapping("/logout")
    @PreAuthorize("hasAuthority('SESSION_OWN')")
    public ResponseEntity<Void> logout() {
        CurrentUser user = CurrentUser.require();
        sessions.endSession(user.sessionId(), "LOGOUT");
        audit.record(AuditAction.LOGOUT, user.societyId(), new AuditLog.Target("member", user.memberId()), Map.of());
        return noContentAndForgetCookie();
    }

    @PostMapping("/logout-all")
    @PreAuthorize("hasAuthority('SESSION_OWN')")
    public ResponseEntity<Void> logoutAll() {
        CurrentUser user = CurrentUser.require();
        int ended = sessions.endAllSessions(user.personId(), "LOGOUT_ALL");
        audit.record(AuditAction.LOGOUT_ALL, user.societyId(), new AuditLog.Target("member", user.memberId()), Map.of("sessions", ended));
        return noContentAndForgetCookie();
    }

    private ResponseEntity<Void> noContentAndForgetCookie() {
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.clear().toString()).build();
    }

    private ResponseEntity<?> answer(RenewalOutcome outcome, HttpServletRequest http, boolean web) {
        if (outcome instanceof RenewalOutcome.Renewed renewed) {
            return tokens(renewed.session(), null);
        }
        if (outcome instanceof RenewalOutcome.TooManyUses tooMany) {
            // 429, no new token, no Set-Cookie: the session lives and the cookie stays (design 14.4)
            throw new HspException(ErrorCode.RATE_LIMITED, "A renewal token was used too often").with("retryAfterSeconds", tooMany.retryAfterSeconds());
        }
        return problem(ErrorCode.UNAUTHORIZED, http, web);
    }

    private ResponseEntity<?> problem(ErrorCode code, HttpServletRequest http, boolean forgetCookie) {
        ProblemDetail detail = problems.create(code, http);
        ResponseEntity.BodyBuilder response = ResponseEntity.status(detail.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON);
        if (forgetCookie) {
            response.header(HttpHeaders.SET_COOKIE, cookie.clear().toString());
        }
        return response.body(detail);
    }

    private static Cookie findCookie(HttpServletRequest http, String name) {
        if (http.getCookies() == null) {
            return null;
        }
        for (Cookie c : http.getCookies()) {
            if (name.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) {
                return c;
            }
        }
        return null;
    }

    /** Body for the client; on web the renewal token and the mark of the device go into cookies and not into the body (AC-2.8, F-025 AC-12.3). */
    private ResponseEntity<TokenResponse> tokens(IssuedSession session, String deviceMark) {
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        String bodyToken = null;
        String bodyMark = null;
        if (session.client() == ClientType.WEB) {
            response.header(HttpHeaders.SET_COOKIE, cookie.issue(session.refreshToken(), session.refreshLifetime()).toString());
            if (deviceMark != null) {
                response.header(HttpHeaders.SET_COOKIE, deviceCookie.issue(deviceMark).toString());
            }
        } else {
            bodyToken = session.refreshToken();
            bodyMark = deviceMark;
        }
        return response.body(new TokenResponse(session.accessToken(), session.expiresInSeconds(), session.personId(), bodyToken, bodyMark));
    }
}
