package com.hsp.people.controller;

import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.people.dto.PersonDetails;
import com.hsp.people.dto.PersonListItem;
import com.hsp.people.service.PeopleQueryService;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The people of my society (design 3.3). The id in the path is the member id; a person of another society is 404. */
@RestController
@RequestMapping("/api/v1/people")
public class PeopleController {

    private final PeopleQueryService query;

    public PeopleController(PeopleQueryService query) {
        this.query = query;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PEOPLE_VIEW')")
    public PageResponse<PersonListItem> list(@RequestParam(required = false) String search,
            @RequestParam(required = false) String role, @RequestParam(required = false) String status,
            @SortableFields({"name", "flatLabel", "invitedAt"}) PageQuery page) {
        return query.list(CurrentUser.require(), search, role, status, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PEOPLE_VIEW')")
    public PersonDetails get(@PathVariable UUID id) {
        return query.get(CurrentUser.require(), id);
    }
}
