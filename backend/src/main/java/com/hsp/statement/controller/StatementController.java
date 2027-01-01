package com.hsp.statement.controller;

import com.hsp.common.limit.LimitedRequest;
import com.hsp.common.limit.RequestLimit;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.paging.PagingParameters;
import com.hsp.common.paging.SortableFields;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.web.UploadBytes;
import com.hsp.statement.dto.LineTab;
import com.hsp.statement.dto.OpenLines;
import com.hsp.statement.dto.PreviewRows;
import com.hsp.statement.dto.PreviewRowsRequest;
import com.hsp.statement.dto.Statement;
import com.hsp.statement.dto.StatementLineItem;
import com.hsp.statement.dto.StatementPage;
import com.hsp.statement.dto.StatementPreview;
import com.hsp.statement.service.StatementLineService;
import com.hsp.statement.service.StatementMatchService;
import com.hsp.statement.service.StatementQueryService;
import com.hsp.statement.service.StatementUploadService;
import com.hsp.statement.service.StatementUploadService.Saved;
import com.hsp.statement.service.StatementUploadService.Upload;
import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Bank statements (F-012.1 design 4.2, 4.3). A file is read in memory and never stored or given out; an id of another society is 404. */
@RestController
@Validated
@RequestMapping("/api/v1/bank-statements")
public class StatementController {

    private final StatementUploadService uploads;
    private final StatementQueryService queries;
    private final StatementMatchService matching;
    private final StatementLineService lines;

    public StatementController(StatementUploadService uploads, StatementQueryService queries, StatementMatchService matching, StatementLineService lines) {
        this.lines = lines;
        this.matching = matching;
        this.uploads = uploads;
        this.queries = queries;
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    @RequestLimit(LimitedRequest.STATEMENT_FILE)
    public StatementPreview preview(@RequestParam("file") MultipartFile file, @RequestParam UUID bankAccountId, @RequestParam(required = false) String layout) throws IOException {
        return uploads.preview(bankAccountId, UploadBytes.read(file), layout);
    }

    @PostMapping("/preview-rows")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    @RequestLimit(LimitedRequest.STATEMENT_ROWS)
    public PreviewRows previewRows(@Valid @RequestBody PreviewRowsRequest request) {
        return uploads.previewRows(request);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    @RequestLimit(LimitedRequest.STATEMENT_FILE)
    public ResponseEntity<Statement> save(@RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey, @RequestParam("file") MultipartFile file, @RequestParam UUID bankAccountId,
            @RequestParam String fileHash, @RequestParam String layout, @RequestParam(defaultValue = "false") boolean accountDigitsConfirmed) throws IOException {
        Saved saved = uploads.save(CurrentUser.require(), idempotencyKey, new Upload(bankAccountId, file.getOriginalFilename(), UploadBytes.read(file), fileHash, layout, accountDigitsConfirmed));
        Statement statement = queries.get(saved.statementId());
        return saved.created() ? ResponseEntity.created(URI.create("/api/v1/bank-statements/" + statement.id())).body(statement) : ResponseEntity.ok(statement);
    }

    @GetMapping
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    @PagingParameters
    public StatementPage list(@RequestParam(required = false) UUID bankAccountId, @Parameter(hidden = true) @SortableFields({}) PageQuery page) {
        return queries.list(bankAccountId, page);
    }

    @GetMapping("/open-count")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public OpenLines openCount() {
        return queries.openLines();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public Statement get(@PathVariable UUID id) {
        return queries.get(id);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    public ResponseEntity<Void> delete(@PathVariable UUID id, @RequestParam Long version) {
        lines.deleteStatement(CurrentUser.require(), id, version);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/match")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    @RequestLimit(LimitedRequest.STATEMENT_MATCH)
    public Statement match(@PathVariable UUID id) {
        matching.match(CurrentUser.require(), id);
        return queries.get(id);
    }

    @GetMapping("/{id}/lines")
    @PreAuthorize("hasAuthority('PAYMENTS_MANAGE')")
    @PagingParameters
    public PageResponse<StatementLineItem> lines(@PathVariable UUID id, @RequestParam LineTab tab, @RequestParam(required = false) @Size(max = 40, message = "{validation.size}") String search,
            @Parameter(hidden = true) @SortableFields({"date", "amount"}) PageQuery page) {
        return queries.lines(id, tab, search, page);
    }
}
