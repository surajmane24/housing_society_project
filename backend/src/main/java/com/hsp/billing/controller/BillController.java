package com.hsp.billing.controller;

import com.hsp.billing.service.DocumentService;
import com.hsp.common.web.FileResponses;
import org.springframework.http.ResponseEntity;
import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.dto.BillFilter;
import com.hsp.billing.dto.BillPaymentStatus;
import com.hsp.billing.dto.BillPage;
import com.hsp.billing.dto.CancelBillRequest;
import com.hsp.billing.dto.CancelMonthRequest;
import com.hsp.billing.dto.CancelMonthResult;
import com.hsp.billing.entity.BillKind;
import com.hsp.billing.entity.BillStatus;
import com.hsp.billing.dto.WaiveLateFeeRequest;
import com.hsp.billing.service.BillCancelService;
import com.hsp.billing.service.LateFeeWaiverService;
import com.hsp.billing.service.BillQueryService;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Bills for the committee: list, details, cancel one, cancel a month (F-004 design 3.5). */
@RestController
@Validated
@RequestMapping("/api/v1/bills")
public class BillController {

    private final BillQueryService queries;
    private final DocumentService documents;
    private final BillCancelService cancels;
    private final LateFeeWaiverService waivers;

    public BillController(BillQueryService queries, BillCancelService cancels, LateFeeWaiverService waivers, DocumentService documents) {
        this.documents = documents;
        this.waivers = waivers;
        this.queries = queries;
        this.cancels = cancels;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('BILLS_VIEW')")
    @PagingParameters
    public BillPage list(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate billDateFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate billDateTo, @RequestParam(required = false) UUID wingId,
            @RequestParam(required = false) UUID flatId, @RequestParam(required = false) BillStatus status,
            @RequestParam(required = false) BillPaymentStatus paymentStatus, @RequestParam(required = false) Boolean overdue,
            @RequestParam(required = false) @Size(max = 30, message = "{validation.size}") String search,
            @RequestParam(required = false) BillKind kind, @RequestParam(required = false) UUID chargeId,
            @Parameter(hidden = true) @SortableFields({"billingMonth", "billNumber", "flatLabel", "total", "dueDate", "billDate"}) PageQuery page) {
        return queries.list(new BillFilter(month, billDateFrom, billDateTo, wingId, flatId, status, paymentStatus, overdue, search, kind, chargeId), page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('BILLS_VIEW')")
    public BillDetails get(@PathVariable UUID id) {
        return queries.get(id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public BillDetails cancel(@PathVariable UUID id, @Valid @RequestBody CancelBillRequest request) {
        return cancels.cancel(CurrentUser.require(), id, request.reason(), request.version());
    }

    @PostMapping("/{id}/waive-late-fee")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public BillDetails waiveLateFee(@PathVariable UUID id, @Valid @RequestBody WaiveLateFeeRequest request) {
        return waivers.waive(CurrentUser.require(), id, request.reason());
    }

    @PostMapping("/cancel-month")
    @PreAuthorize("hasAuthority('BILLING_MANAGE')")
    public CancelMonthResult cancelMonth(@Valid @RequestBody CancelMonthRequest request) {
        return cancels.cancelMonth(CurrentUser.require(), request.month(), request.confirmMonth(), request.reason());
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAuthority('BILLS_VIEW')")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        DocumentService.Document d = documents.bill(id);
        return FileResponses.pdf(d.bytes(), d.fileName());
    }
}
