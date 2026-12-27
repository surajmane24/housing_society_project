package com.hsp.account.controller;

import com.hsp.account.dto.ChangePersonEmailRequest;
import com.hsp.account.service.PersonLoginEmailService;
import com.hsp.common.security.CurrentUser;
import com.hsp.people.dto.PersonDetails;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** A Society Admin gives another person of his society a login address (F-025 US-9, S-7). Not in {@code PeopleController}: {@code people} does not know {@code account}. */
@RestController
@RequestMapping("/api/v1/people/{id}/login-email")
public class PersonLoginEmailController {

    private final PersonLoginEmailService service;

    public PersonLoginEmailController(PersonLoginEmailService service) {
        this.service = service;
    }

    @PutMapping
    @PreAuthorize("hasAuthority('PEOPLE_LOGIN_EMAIL')")
    public PersonDetails change(@PathVariable UUID id, @Valid @RequestBody ChangePersonEmailRequest request) {
        return service.changeByAdmin(CurrentUser.require(), id, request.email(), request.version());
    }
}
