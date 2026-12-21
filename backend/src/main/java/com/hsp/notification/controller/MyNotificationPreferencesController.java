package com.hsp.notification.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.notification.dto.MyNotificationSettings;
import com.hsp.notification.dto.MyNotificationSettingsUpdate;
import com.hsp.notification.service.PreferenceService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** N6, N7 (US-9): my own notification switches. The member always comes from the login, never from the request (AC-9.5). */
@RestController
@RequestMapping("/api/v1/me/notification-settings")
public class MyNotificationPreferencesController {

    private final PreferenceService preferences;

    public MyNotificationPreferencesController(PreferenceService preferences) {
        this.preferences = preferences;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public MyNotificationSettings get() {
        return preferences.get(CurrentUser.require());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('NOTIFICATIONS_OWN')")
    public MyNotificationSettings save(@Valid @RequestBody MyNotificationSettingsUpdate request) {
        return preferences.save(CurrentUser.require(), request);
    }
}
