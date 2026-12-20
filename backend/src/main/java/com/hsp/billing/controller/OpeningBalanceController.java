package com.hsp.billing.controller;

import com.hsp.billing.dto.OpeningBalances;
import com.hsp.billing.dto.OpeningBalancesUpdate;
import com.hsp.billing.service.OpeningBalanceService;
import com.hsp.common.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Opening balances (F-005 E8): the "As on" date and the amount of every flat. */
@RestController
@Validated
@RequestMapping("/api/v1/opening-balances")
public class OpeningBalanceController {

    private final OpeningBalanceService service;

    public OpeningBalanceController(OpeningBalanceService service) {
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    public OpeningBalances get() {
        return service.get();
    }

    @PutMapping
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public OpeningBalances save(@Valid @RequestBody OpeningBalancesUpdate request) {
        return service.save(CurrentUser.require(), request);
    }
}
