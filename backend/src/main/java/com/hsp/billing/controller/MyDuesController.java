package com.hsp.billing.controller;

import com.hsp.billing.service.DocumentService;
import com.hsp.common.web.FileResponses;
import org.springframework.http.ResponseEntity;
import com.hsp.billing.dto.MyDues;
import com.hsp.billing.dto.MyPaymentPage;
import com.hsp.billing.dto.PaymentDetails;
import com.hsp.billing.service.MyDuesService;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import io.swagger.v3.oas.annotations.Parameter;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** My dues and my payments (F-005 E16, E17). The scope comes from the caller's links, not from the request. */
@RestController
@RequestMapping("/api/v1")
public class MyDuesController {

    private final MyDuesService service;
    private final DocumentService documents;

    public MyDuesController(MyDuesService service, DocumentService documents) {
        this.documents = documents;
        this.service = service;
    }

    @GetMapping("/my-dues")
    @PreAuthorize("hasAuthority('MY_DUES')")
    public MyDues dues() {
        return service.dues(CurrentUser.require());
    }

    @GetMapping("/my-payments")
    @PreAuthorize("hasAuthority('MY_DUES')")
    @PagingParameters
    public MyPaymentPage payments(@RequestParam(required = false) UUID flatId, @Parameter(hidden = true) @SortableFields({"receiptNumber"}) PageQuery page) {
        return service.payments(CurrentUser.require(), flatId, page);
    }

    @GetMapping("/my-payments/{id}")
    @PreAuthorize("hasAuthority('MY_DUES')")
    public PaymentDetails payment(@PathVariable UUID id) {
        return service.payment(CurrentUser.require(), id);
    }

    @GetMapping("/my-payments/{id}/receipt")
    @PreAuthorize("hasAuthority('MY_DUES')")
    public ResponseEntity<byte[]> receipt(@PathVariable UUID id) {
        DocumentService.Document d = documents.myReceipt(CurrentUser.require(), id);
        return FileResponses.pdf(d.bytes(), d.fileName());
    }
}
