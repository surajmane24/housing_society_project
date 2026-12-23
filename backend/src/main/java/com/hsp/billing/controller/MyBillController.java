package com.hsp.billing.controller;

import com.hsp.billing.service.DocumentService;
import com.hsp.common.web.FileResponses;
import org.springframework.http.ResponseEntity;
import com.hsp.billing.dto.BillDetails;
import com.hsp.billing.dto.MyBillPage;
import com.hsp.billing.service.MyBillsService;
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

/** The bills of the caller's own flats (F-004 design 3.6). Scope comes from the caller's links, not from the request. */
@RestController
@RequestMapping("/api/v1/my-bills")
public class MyBillController {

    private final MyBillsService service;
    private final DocumentService documents;

    public MyBillController(MyBillsService service, DocumentService documents) {
        this.documents = documents;
        this.service = service;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('MY_BILLS')")
    @PagingParameters
    public MyBillPage list(@RequestParam(required = false) UUID flatId, @Parameter(hidden = true) @SortableFields({"billingMonth", "billDate"}) PageQuery page) {
        return service.list(CurrentUser.require(), flatId, page);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('MY_BILLS')")
    public BillDetails get(@PathVariable UUID id) {
        return service.get(CurrentUser.require(), id);
    }

    @GetMapping("/{id}/pdf")
    @PreAuthorize("hasAuthority('MY_BILLS')")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id) {
        DocumentService.Document d = documents.myBill(CurrentUser.require(), id);
        return FileResponses.pdf(d.bytes(), d.fileName());
    }
}
