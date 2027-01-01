package com.hsp.statement.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.statement.dto.BankAccountCreate;
import com.hsp.statement.dto.BankAccountItem;
import com.hsp.statement.dto.BankAccountList;
import com.hsp.statement.dto.BankAccountUpdate;
import com.hsp.statement.service.BankAccountService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The bank accounts whose statements are uploaded (F-012.1 design 4.1, E1 to E4). One of another society is 404. */
@RestController
@RequestMapping("/api/v1/bank-accounts")
public class BankAccountController {

    private final BankAccountService accounts;

    public BankAccountController(BankAccountService accounts) {
        this.accounts = accounts;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public BankAccountList list() {
        return accounts.list();
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public ResponseEntity<BankAccountItem> create(@Valid @RequestBody BankAccountCreate request) {
        BankAccountItem created = accounts.create(CurrentUser.require(), request);
        return ResponseEntity.created(URI.create("/api/v1/bank-accounts/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public BankAccountItem update(@PathVariable UUID id, @Valid @RequestBody BankAccountUpdate request) {
        return accounts.update(CurrentUser.require(), id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam Long version) {
        accounts.delete(CurrentUser.require(), id, version);
        return ResponseEntity.noContent().build();
    }
}
