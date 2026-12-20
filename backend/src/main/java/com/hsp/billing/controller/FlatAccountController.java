package com.hsp.billing.controller;

import com.hsp.billing.dto.FlatAccount;
import com.hsp.billing.service.FlatAccountService;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** The account of one flat for the committee (F-005 E1). */
@RestController
@RequestMapping("/api/v1/flat-accounts")
public class FlatAccountController {

    private final FlatAccountService accounts;

    public FlatAccountController(FlatAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/{flatId}")
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    public FlatAccount get(@PathVariable UUID flatId) {
        return accounts.get(flatId);
    }
}
