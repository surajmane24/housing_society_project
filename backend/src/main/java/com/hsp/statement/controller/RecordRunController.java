package com.hsp.statement.controller;

import com.hsp.common.limit.LimitedRequest;
import com.hsp.common.limit.RequestLimit;
import com.hsp.common.security.CurrentUser;
import com.hsp.statement.dto.RecordRun;
import com.hsp.statement.dto.RecordRunRequest;
import com.hsp.statement.dto.RecordSummary;
import com.hsp.statement.service.RecordRunService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Recording the ready lines of a statement as payments (F-012.1 design 4.4). A run belongs to the person who started it. */
@RestController
@RequestMapping("/api/v1")
public class RecordRunController {

    private final RecordRunService runs;

    public RecordRunController(RecordRunService runs) {
        this.runs = runs;
    }

    @GetMapping("/bank-statements/{id}/record-summary")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public RecordSummary summary(@PathVariable UUID id) {
        return runs.summary(id);
    }

    @PostMapping("/bank-statements/{id}/record-runs")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    @RequestLimit(LimitedRequest.STATEMENT_RECORD)
    public ResponseEntity<RecordRun> start(@PathVariable UUID id, @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey, @Valid @RequestBody RecordRunRequest request) {
        RecordRunService.Started started = runs.start(CurrentUser.require(), id, idempotencyKey, request);
        return started.created() ? ResponseEntity.created(URI.create("/api/v1/bank-statement-record-runs/" + started.run().id())).body(started.run()) : ResponseEntity.ok(started.run());
    }

    @PostMapping("/bank-statement-record-runs/{id}/next")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public RecordRun next(@PathVariable UUID id) {
        return runs.next(CurrentUser.require(), id);
    }

    @GetMapping("/bank-statement-record-runs/{id}")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public RecordRun get(@PathVariable UUID id) {
        return runs.get(CurrentUser.require(), id);
    }
}
