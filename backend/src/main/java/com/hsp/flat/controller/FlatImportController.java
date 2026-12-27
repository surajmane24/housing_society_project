package com.hsp.flat.controller;

import com.hsp.common.limit.LimitedRequest;
import com.hsp.common.limit.RequestLimit;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.web.UploadBytes;
import com.hsp.flat.dto.ImportPreview;
import com.hsp.flat.dto.ImportResult;
import com.hsp.flat.service.FlatImportService;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.io.IOException;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Import of wings, flats and residents from Excel (F-003 US-11, design 3.7). Society Admin only; web only (Q10). Nothing is stored as a file. */
@RestController
@RequestMapping("/api/v1/flat-imports")
public class FlatImportController {

    static final MediaType XLSX = MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final FlatImportService service;

    public FlatImportController(FlatImportService service) {
        this.service = service;
    }

    @GetMapping("/template")
    @PreAuthorize("hasAuthority('FLATS_IMPORT')")
    @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> template() {
        return file(service.template(), "hsp-flats-import-template.xlsx");
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('FLATS_IMPORT')")
    @RequestLimit(LimitedRequest.FLAT_IMPORT_PREVIEW)
    public ImportPreview preview(@RequestParam("file") MultipartFile file) throws IOException {
        return service.preview(CurrentUser.require(), file.getOriginalFilename(), UploadBytes.read(file));
    }

    @PostMapping(value = "/error-file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('FLATS_IMPORT')")
    @RequestLimit(LimitedRequest.FLAT_IMPORT_ERROR_FILE)
    @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> errorFile(@RequestParam("file") MultipartFile file) throws IOException {
        return file(service.errorFile(CurrentUser.require(), UploadBytes.read(file)), "import-errors.xlsx");
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('FLATS_IMPORT')")
    @RequestLimit(LimitedRequest.FLAT_IMPORT)
    public ImportResult run(@RequestParam("file") MultipartFile file, @RequestParam("fileHash") String fileHash) throws IOException {
        return service.importFile(CurrentUser.require(), file.getOriginalFilename(), UploadBytes.read(file), fileHash);
    }

    static ResponseEntity<byte[]> file(byte[] bytes, String name) {
        return ResponseEntity.ok()
                .contentType(XLSX)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name).build().toString())
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .body(bytes);
    }
}
