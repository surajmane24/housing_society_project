package com.hsp.expense.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.common.web.FileResponses;
import com.hsp.common.web.UploadBytes;
import com.hsp.expense.dto.UploadedExpenseFile;
import com.hsp.expense.service.ExpenseFiles;
import com.hsp.expense.service.ExpenseFiles.Download;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.io.IOException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * The bill files (F-007 design 3, E11 to E13): one file per upload, attached by id with the save. The name and the type the browser sends are
 * never read. A file is only ever sent as a download, checked at every request; there is no link that works without a login (BR-14).
 */
@RestController
@RequestMapping("/api/v1")
public class ExpenseFileController {

    private final ExpenseFiles files;

    public ExpenseFileController(ExpenseFiles files) {
        this.files = files;
    }

    @PostMapping(value = "/expense-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('EXPENSES_MANAGE')")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadedExpenseFile upload(@RequestParam("file") MultipartFile file) throws IOException {
        return UploadedExpenseFile.of(files.upload(CurrentUser.require(), UploadBytes.read(file)));
    }

    @DeleteMapping("/expense-files/{fileId}")
    @PreAuthorize("hasAuthority('EXPENSES_MANAGE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discard(@PathVariable UUID fileId) {
        files.discard(CurrentUser.require(), fileId);
    }

    @GetMapping("/expenses/{id}/files/{fileId}")
    @PreAuthorize("hasAuthority('EXPENSES_VIEW')")
    @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> download(@PathVariable UUID id, @PathVariable UUID fileId) {
        Download d = files.download(id, fileId);
        return FileResponses.attachment(d.content().bytes(), d.fileName(), MediaType.parseMediaType(d.content().contentType()));
    }
}
