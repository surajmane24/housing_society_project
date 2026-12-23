package com.hsp.billing.controller;

import com.hsp.billing.dto.ChargeDefaults;
import com.hsp.billing.dto.ChargePreview;
import com.hsp.billing.dto.OneTimeChargeDetails;
import com.hsp.billing.dto.OneTimeChargeForm;
import com.hsp.billing.dto.OneTimeChargeIssueRequest;
import com.hsp.billing.service.OneTimeChargeService;
import com.hsp.billing.service.OneTimeChargeService.Issued;
import com.hsp.common.security.CurrentUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** One-time charges for the committee (F-006 design 3.1, E1 to E6). There is no PUT, PATCH or DELETE: a charge is never changed, only cancelled (AC-5.5). */
@RestController
@Validated
@RequestMapping("/api/v1/one-time-charges")
public class OneTimeChargeController {

    private final OneTimeChargeService service;

    public OneTimeChargeController(OneTimeChargeService service) {
        this.service = service;
    }

    @GetMapping("/defaults")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ChargeDefaults defaults() {
        return service.defaults();
    }

    @PostMapping("/preview")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ChargePreview preview(@Valid @RequestBody OneTimeChargeForm form) {
        return service.preview(form);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ResponseEntity<OneTimeChargeDetails> issue(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody OneTimeChargeIssueRequest request) {
        Issued r = service.issue(CurrentUser.require(), idempotencyKey, request.charge(), request.previewToken());
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.charge());
    }
}
