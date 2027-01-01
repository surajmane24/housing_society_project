package com.hsp.statement.controller;

import com.hsp.statement.dto.PaymentOrigin;
import com.hsp.statement.service.StatementQueryService;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What a person does with one line (F-012.1 design 4.3, E14 to E19). Every change carries the version he saw; one of another society is 404. */
@RestController
@RequestMapping("/api/v1/bank-statement-lines")
public class StatementLineController {

    private final StatementQueryService queries;

    public StatementLineController(StatementQueryService queries) {
        this.queries = queries;
    }

    @GetMapping("/by-payment/{paymentId}")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public PaymentOrigin byPayment(@PathVariable UUID paymentId) {
        return queries.origin(paymentId);
    }
}
