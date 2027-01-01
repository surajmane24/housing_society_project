package com.hsp.statement.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.statement.dto.LineChangeRequest;
import com.hsp.statement.dto.LineFlatsRequest;
import com.hsp.statement.dto.LineVersionRequest;
import com.hsp.statement.dto.PaymentOrigin;
import com.hsp.statement.dto.SetAsideRequest;
import com.hsp.statement.dto.StatementLineItem;
import com.hsp.statement.service.StatementLineService;
import com.hsp.statement.service.StatementQueryService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** What a person does with one line (F-012.1 design 4.3, E14 to E19). Every change carries the version he saw; one of another society is 404. */
@RestController
@RequestMapping("/api/v1/bank-statement-lines")
public class StatementLineController {

    private final StatementQueryService queries;
    private final StatementLineService lines;

    public StatementLineController(StatementQueryService queries, StatementLineService lines) {
        this.lines = lines;
        this.queries = queries;
    }

    @PutMapping("/{id}/flats")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public StatementLineItem choose(@PathVariable UUID id, @Valid @RequestBody LineFlatsRequest request) {
        return lines.choose(CurrentUser.require(), id, request);
    }

    @DeleteMapping("/{id}/flats")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public StatementLineItem forgetChoice(@PathVariable UUID id, @RequestParam Long version) {
        return lines.forgetChoice(CurrentUser.require(), id, version);
    }

    @PatchMapping("/{id}")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public StatementLineItem change(@PathVariable UUID id, @Valid @RequestBody LineChangeRequest request) {
        return lines.change(CurrentUser.require(), id, request);
    }

    @PostMapping("/{id}/set-aside")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public StatementLineItem setAside(@PathVariable UUID id, @Valid @RequestBody SetAsideRequest request) {
        return lines.setAside(CurrentUser.require(), id, request);
    }

    @PostMapping("/{id}/bring-back")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public StatementLineItem bringBack(@PathVariable UUID id, @Valid @RequestBody LineVersionRequest request) {
        return lines.bringBack(CurrentUser.require(), id, request.version());
    }

    @GetMapping("/by-payment/{paymentId}")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public PaymentOrigin byPayment(@PathVariable UUID paymentId) {
        return queries.origin(paymentId);
    }
}
