package com.hsp.billing.controller;

import com.hsp.billing.service.DocumentService;
import com.hsp.common.web.FileResponses;
import com.hsp.billing.dto.PaymentCreate;
import com.hsp.billing.dto.PaymentDetails;
import com.hsp.billing.dto.PaymentFilter;
import com.hsp.billing.dto.PaymentPage;
import com.hsp.billing.dto.PaymentPreview;
import com.hsp.billing.dto.PaymentPreviewRequest;
import com.hsp.billing.dto.PaymentResult;
import com.hsp.billing.dto.PaymentReverseRequest;
import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.PaymentStatus;
import com.hsp.billing.service.PaymentExportService;
import com.hsp.billing.service.PaymentQueryService;
import com.hsp.billing.service.PaymentService;
import com.hsp.billing.service.PaymentService.Recorded;
import com.hsp.common.export.ExcelAnswer;
import com.hsp.common.export.ExportFormat;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortParameter;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Payments for the committee (F-005 design 3.1, E2 to E6). There is no PUT, PATCH or DELETE: a payment is reversed, never edited (AC-5.5). */
@RestController
@Validated
@RequestMapping("/api/v1/payments")
public class PaymentController {

    private final PaymentService service;
    private final DocumentService documents;
    private final PaymentQueryService queries;
    private final PaymentExportService exports;

    public PaymentController(PaymentService service, PaymentQueryService queries, DocumentService documents, PaymentExportService exports) {
        this.exports = exports;
        this.documents = documents;
        this.service = service;
        this.queries = queries;
    }

    @PostMapping("/preview")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public PaymentPreview preview(@Valid @RequestBody PaymentPreviewRequest request) {
        return queries.preview(request.flatId(), request.amount());
    }

    @PostMapping
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public ResponseEntity<PaymentResult> record(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey, @Valid @RequestBody PaymentCreate request) {
        Recorded r = service.record(CurrentUser.require(), idempotencyKey, request);
        return ResponseEntity.status(r.created() ? HttpStatus.CREATED : HttpStatus.OK).body(r.result());
    }

    @GetMapping
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    @PagingParameters
    public PaymentPage list(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate receivedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate receivedTo, @RequestParam(required = false) UUID wingId,
            @RequestParam(required = false) UUID flatId, @RequestParam(required = false) PaymentMode mode, @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) @Size(max = 40, message = "{validation.size}") String search,
            @Parameter(hidden = true) @SortableFields({"receiptNumber", "receivedOn", "amount", "flatLabel"}) PageQuery page) {
        return queries.list(new PaymentFilter(receivedFrom, receivedTo, wingId, flatId, mode, status, search), page);
    }

    /** F-012 E9: every payment of the list with these filters in this order, as Excel; only for a period of at most 366 days. */
    @GetMapping("/export")
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    @SortParameter
    @ExcelAnswer
    public ResponseEntity<byte[]> exportPayments(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate receivedFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate receivedTo, @RequestParam(required = false) UUID wingId,
            @RequestParam(required = false) UUID flatId, @RequestParam(required = false) PaymentMode mode, @RequestParam(required = false) PaymentStatus status,
            @RequestParam(required = false) @Size(max = 40, message = "{validation.size}") String search,
            @Parameter(required = true, schema = @Schema(allowableValues = "xlsx")) @RequestParam(required = false) String format,
            @Parameter(hidden = true) @SortableFields({"receiptNumber", "receivedOn", "amount", "flatLabel"}) PageQuery order) {
        ExportFormat f = ExportFormat.parse(format, ExportFormat.XLSX);
        return exports.export(CurrentUser.require(), new PaymentFilter(receivedFrom, receivedTo, wingId, flatId, mode, status, search), order, f).response();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    public PaymentDetails get(@PathVariable UUID id) {
        return queries.get(id);
    }

    @GetMapping("/{id}/receipt")
    @PreAuthorize("hasAuthority('DUES_VIEW')")
    public ResponseEntity<byte[]> receipt(@PathVariable UUID id) {
        DocumentService.Document d = documents.receipt(id);
        return FileResponses.pdf(d.bytes(), d.fileName());
    }

    @PostMapping("/{id}/reverse")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public PaymentDetails reverse(@PathVariable UUID id, @Valid @RequestBody PaymentReverseRequest request) {
        return service.reverse(CurrentUser.require(), id, request.kind(), request.reason(), request.version());
    }
}
