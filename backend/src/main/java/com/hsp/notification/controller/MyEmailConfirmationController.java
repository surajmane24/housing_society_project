package com.hsp.notification.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.notification.dto.EmailCodeRequest;
import com.hsp.notification.dto.EmailCodeRequested;
import com.hsp.notification.dto.EmailConfirmed;
import com.hsp.notification.service.EmailConfirmationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** N8 and N9 (US-6): the caller confirms his own e-mail address. The member always comes from the login, never from the request. */
@RestController
@RequestMapping("/api/v1/me/email-confirmation")
public class MyEmailConfirmationController {

    private final EmailConfirmationService confirmation;

    public MyEmailConfirmationController(EmailConfirmationService confirmation) {
        this.confirmation = confirmation;
    }

    /** Sends a 6-digit code to the address of the profile. */
    @PostMapping
    @ResponseStatus(HttpStatus.ACCEPTED)
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public EmailCodeRequested request() {
        return confirmation.requestCode(CurrentUser.require());
    }

    /** Checks the code; the address is confirmed when it is right. */
    @PostMapping("/verify")
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public EmailConfirmed verify(@Valid @RequestBody EmailCodeRequest request) {
        return confirmation.verify(CurrentUser.require(), request.code());
    }
}
