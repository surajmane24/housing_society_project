package com.hsp.notification.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.notification.dto.SocietyNotificationSettingsUpdate;
import com.hsp.notification.dto.SocietyNotificationSettingsView;
import com.hsp.notification.service.SocietyNotificationSettingsService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** N13, N14 (US-11): the notification settings of my society. Society Admin and Treasurer only (AC-11.3). */
@RestController
@RequestMapping("/api/v1/notification-settings")
public class SocietyNotificationSettingsController {

    private final SocietyNotificationSettingsService settings;

    public SocietyNotificationSettingsController(SocietyNotificationSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('NOTIFICATION_SETTINGS_MANAGE')")
    public SocietyNotificationSettingsView get() {
        return settings.get();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('NOTIFICATION_SETTINGS_MANAGE')")
    public SocietyNotificationSettingsView save(@Valid @RequestBody SocietyNotificationSettingsUpdate request) {
        return settings.save(CurrentUser.require(), request);
    }
}
