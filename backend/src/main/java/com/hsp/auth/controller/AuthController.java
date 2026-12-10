package com.hsp.auth.controller;

import com.hsp.auth.dto.ClientType;
import com.hsp.auth.dto.LoginRequest;
import com.hsp.auth.dto.OtpRequest;
import com.hsp.auth.dto.OtpResponse;
import com.hsp.auth.dto.TokenResponse;
import com.hsp.auth.service.LoginCodeService;
import com.hsp.auth.service.LoginCodeService.LoginOutcome;
import com.hsp.auth.service.RefreshCookie;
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

    public AuthController(LoginCodeService codes, RefreshCookie cookie) {
        this.codes = codes;
        this.cookie = cookie;
    }

    /** The caller address is the direct connection only; {@code X-Forwarded-For} is not trusted (design 7). */
    @PostMapping("/otp")
    @PublicEndpoint
    @ResponseStatus(HttpStatus.ACCEPTED)
    public OtpResponse requestCode(@Valid @RequestBody OtpRequest request, HttpServletRequest http) {
        return codes.requestCode(MobileNumber.of(request.mobile()), http.getRemoteAddr());
    }

    @PostMapping("/login")
    @PublicEndpoint
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        LoginOutcome outcome = codes.login(MobileNumber.of(request.mobile()), request.code(), request.client());
        // Thrown here, after the transaction ended, so the attempt counter stays counted (trap 1)
        if (outcome instanceof LoginOutcome.Incorrect incorrect) {
            throw new HspException(ErrorCode.OTP_INCORRECT, "Wrong code").with("triesLeft", incorrect.triesLeft());
        }
        if (!(outcome instanceof LoginOutcome.Success success)) {
            throw new HspException(ErrorCode.OTP_NOT_VALID, "Code not valid");
        }
        return tokens(success.session());
    }

    /** Body for the client; on web the renewal token goes into the cookie and not into the body (AC-2.8). */
    private ResponseEntity<TokenResponse> tokens(IssuedSession session) {
        ResponseEntity.BodyBuilder response = ResponseEntity.ok();
        String bodyToken = null;
        if (session.client() == ClientType.WEB) {
            response.header(HttpHeaders.SET_COOKIE, cookie.issue(session.refreshToken(), session.refreshLifetime()).toString());
        } else {
            bodyToken = session.refreshToken();
        }
        return response.body(new TokenResponse(session.accessToken(), session.expiresInSeconds(), session.personId(), bodyToken));
    }
}
