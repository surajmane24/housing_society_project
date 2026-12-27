package com.hsp.billing.controller;

import com.hsp.billing.dto.BillPreview;
import com.hsp.billing.dto.BillRunDetails;
import com.hsp.billing.dto.BillRunListItem;
import com.hsp.billing.dto.GenerateRequest;
import com.hsp.billing.entity.BillRunStatus;
import com.hsp.billing.service.BillRunService;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.limit.LimitedRequest;
import com.hsp.common.limit.RequestLimit;
import com.hsp.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import java.net.URI;
import java.time.YearMonth;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Preview, generate and list of bill runs (F-004 design 3.4). Months are {@code yyyy-MM}. */
@RestController
@RequestMapping("/api/v1/bill-runs")
public class BillRunController {

    private final BillRunService runs;

    public BillRunController(BillRunService runs) {
        this.runs = runs;
    }

    @GetMapping("/preview")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    @RequestLimit(LimitedRequest.BILL_RUN_PREVIEW)
    public BillPreview preview(@RequestParam @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        return runs.preview(month);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public ResponseEntity<BillRunDetails> generate(@Valid @RequestBody GenerateRequest request) {
        BillRunDetails created = runs.generate(CurrentUser.require(), request.month());
        return ResponseEntity.created(URI.create("/api/v1/bill-runs/" + created.id())).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('BILLS_VIEW')")
    @PagingParameters
    public PageResponse<BillRunListItem> list(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @RequestParam(required = false) BillRunStatus status, @Parameter(hidden = true) @SortableFields({"startedAt"}) PageQuery page) {
        return runs.list(month, status, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('BILLS_VIEW')")
    public BillRunDetails get(@PathVariable UUID id) {
        return runs.get(id);
    }
}
