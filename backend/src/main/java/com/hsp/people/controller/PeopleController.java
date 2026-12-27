package com.hsp.people.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.people.dto.ChangeMobileRequest;
import com.hsp.people.dto.EmailSummary;
import com.hsp.people.dto.InviteRequest;
import com.hsp.people.dto.PersonDetails;
import com.hsp.people.dto.PersonListItem;
import com.hsp.people.dto.UpdatePersonRequest;
import com.hsp.people.dto.VersionRequest;
import com.hsp.people.service.PeopleCommandService;
import com.hsp.people.service.PeopleQueryService;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The people of my society (design 3.3). The id in the path is the member id; a person of another society is 404. */
@RestController
@RequestMapping("/api/v1/people")
public class PeopleController {

    private final PeopleQueryService query;
    private final PeopleCommandService commands;

    public PeopleController(PeopleQueryService query, PeopleCommandService commands) {
        this.query = query;
        this.commands = commands;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PEOPLE_VIEW')")
    @PagingParameters
    public PageResponse<PersonListItem> list(@RequestParam(required = false) String search,
            @RequestParam(required = false) String role, @RequestParam(required = false) String status,
            @RequestParam(required = false) Boolean linked,
            @Parameter(schema = @Schema(allowableValues = {"MISSING", "NOT_CONFIRMED", "CONFIRMED"})) @RequestParam(required = false) String emailState,
            @Parameter(hidden = true) @SortableFields({"name", "invitedAt"}) PageQuery page) {
        return query.list(CurrentUser.require(), search, role, status, linked, emailState, page);
    }

    /** F-025 AC-7.5: how many people cannot log in for want of an address. */
    @GetMapping("/email-summary")
    @PreAuthorize("hasAuthority('PEOPLE_LOGIN_EMAIL')")
    public EmailSummary emailSummary() {
        return query.emailSummary();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PEOPLE_VIEW')")
    public PersonDetails get(@PathVariable UUID id) {
        return query.get(CurrentUser.require(), id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PEOPLE_INVITE')")
    public ResponseEntity<PersonDetails> invite(@Valid @RequestBody InviteRequest request) {
        PersonDetails created = commands.invite(CurrentUser.require(), request);
        return ResponseEntity.created(URI.create("/api/v1/people/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PEOPLE_EDIT')")
    public PersonDetails update(@PathVariable UUID id, @Valid @RequestBody UpdatePersonRequest request) {
        return commands.update(CurrentUser.require(), id, request);
    }

    @PutMapping("/{id}/mobile")
    @PreAuthorize("hasAuthority('PEOPLE_EDIT')")
    public PersonDetails changeMobile(@PathVariable UUID id, @Valid @RequestBody ChangeMobileRequest request) {
        return commands.changeMobile(CurrentUser.require(), id, request);
    }

    @PostMapping("/{id}/deactivate")
    @PreAuthorize("hasAuthority('PEOPLE_DEACTIVATE')")
    public PersonDetails deactivate(@PathVariable UUID id, @Valid @RequestBody VersionRequest request) {
        return commands.deactivate(CurrentUser.require(), id, request.version());
    }

    @PostMapping("/{id}/reactivate")
    @PreAuthorize("hasAuthority('PEOPLE_DEACTIVATE')")
    public PersonDetails reactivate(@PathVariable UUID id, @Valid @RequestBody VersionRequest request) {
        return commands.reactivate(CurrentUser.require(), id, request.version());
    }

    @PostMapping("/{id}/invite/renew")
    @PreAuthorize("hasAuthority('PEOPLE_INVITE')")
    public PersonDetails renewInvite(@PathVariable UUID id, @Valid @RequestBody VersionRequest request) {
        return commands.renewInvite(CurrentUser.require(), id, request.version());
    }

    @PostMapping("/{id}/invite/cancel")
    @PreAuthorize("hasAuthority('PEOPLE_INVITE')")
    public ResponseEntity<Void> cancelInvite(@PathVariable UUID id, @Valid @RequestBody VersionRequest request) {
        commands.cancelInvite(CurrentUser.require(), id, request.version());
        return ResponseEntity.noContent().build();
    }
}
