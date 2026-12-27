package com.hsp.account.controller;

import com.hsp.account.dto.EmailChangeState;
import com.hsp.account.dto.NewAddressCodeRequest;
import com.hsp.account.dto.NewAddressRequest;
import com.hsp.account.dto.ProofCodeRequest;
import com.hsp.account.service.LoginEmailChangeService;
import com.hsp.common.security.CurrentUser;
import com.hsp.people.dto.MeDto;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** I change the address my login codes go to (F-025 US-8, S-62). The person and the session come from the token; there is no id in any request. */
@RestController
@RequestMapping("/api/v1/me/login-email/change")
public class MyLoginEmailController {

    private final LoginEmailChangeService service;

    public MyLoginEmailController(LoginEmailChangeService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public EmailChangeState state() {
        return service.state(CurrentUser.require());
    }

    /** Starts again from the beginning: a code goes to the current address. */
    @PostMapping
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public EmailChangeState start() {
        return service.start(CurrentUser.require());
    }

    @PostMapping("/current-code")
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public EmailChangeState proveCurrent(@Valid @RequestBody ProofCodeRequest request) {
        return service.proveCurrent(CurrentUser.require(), request.code());
    }

    @PostMapping("/new-address")
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public EmailChangeState newAddress(@Valid @RequestBody NewAddressRequest request) {
        return service.newAddress(CurrentUser.require(), request.email());
    }

    @PostMapping("/new-code")
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public MeDto finish(@Valid @RequestBody NewAddressCodeRequest request) {
        return service.finish(CurrentUser.require(), request.email(), request.code());
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public void cancel() {
        service.cancel(CurrentUser.require());
    }
}
