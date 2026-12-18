package com.hsp.billing.controller;

import com.hsp.billing.dto.BillingSettingsUpdate;
import com.hsp.billing.dto.BillingSettingsView;
import com.hsp.billing.service.BillingSettingsService;
import com.hsp.common.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Billing settings of my society (F-004 design 3.2). */
@RestController
@RequestMapping("/api/v1/billing-settings")
public class BillingSettingsController {

    private final BillingSettingsService settings;

    public BillingSettingsController(BillingSettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public BillingSettingsView get() {
        return settings.get();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public BillingSettingsView save(@Valid @RequestBody BillingSettingsUpdate request) {
        return settings.save(CurrentUser.require(), request);
    }
}
