package com.hsp.statement.controller;

import com.hsp.common.limit.LimitedRequest;
import com.hsp.common.limit.RequestLimit;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.web.UploadBytes;
import com.hsp.statement.dto.PreviewRows;
import com.hsp.statement.dto.PreviewRowsRequest;
import com.hsp.statement.dto.Statement;
import com.hsp.statement.dto.StatementPreview;
import com.hsp.statement.service.StatementQueryService;
import com.hsp.statement.service.StatementUploadService;
import com.hsp.statement.service.StatementUploadService.Saved;
import com.hsp.statement.service.StatementUploadService.Upload;
import jakarta.validation.Valid;
import java.io.IOException;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Bank statements (F-012.1 design 4.2, 4.3). A file is read in memory and never stored or given out; an id of another society is 404. */
@RestController
@RequestMapping("/api/v1/bank-statements")
public class StatementController {

    private final StatementUploadService uploads;
    private final StatementQueryService queries;

    public StatementController(StatementUploadService uploads, StatementQueryService queries) {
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
}
