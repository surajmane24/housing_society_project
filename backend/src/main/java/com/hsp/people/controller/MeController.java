package com.hsp.people.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.people.dto.ActivationRequest;
import com.hsp.people.dto.MeDto;
import com.hsp.people.dto.UpdateMeRequest;
import com.hsp.people.service.ProfileService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** My own profile. No id in the path, so nobody can ask for another person (AC-7.6). */
@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final ProfileService profile;

    public MeController(ProfileService profile) {
        this.profile = profile;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public MeDto me() {
        return profile.me(CurrentUser.require());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public MeDto update(@Valid @RequestBody UpdateMeRequest request) {
        return profile.update(CurrentUser.require(), request);
    }

    @PostMapping("/activation")
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    public MeDto activate(@Valid @RequestBody ActivationRequest request) {
        return profile.activate(CurrentUser.require(), request);
    }
}
