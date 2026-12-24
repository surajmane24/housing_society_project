package com.hsp.notice.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.common.web.FileResponses;
import com.hsp.common.web.UploadBytes;
import com.hsp.notice.dto.UploadedNoticeFile;
import com.hsp.notice.service.NoticeCommandService;
import com.hsp.notice.service.NoticeFiles;
import com.hsp.notice.service.NoticeFiles.Download;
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
 * The files of notices (F-008 design 3.1, N11 to N14): one file per upload, attached by id with the save. The name and the type the browser
 * sends are never read. A file is only ever sent as a download, and the rule of its notice is asked at every request (US-10).
 */
@RestController
@RequestMapping("/api/v1")
public class NoticeFileController {

    private final NoticeFiles files;
    private final NoticeCommandService commands;

    public NoticeFileController(NoticeFiles files, NoticeCommandService commands) {
        this.files = files;
        this.commands = commands;
    }

    @PostMapping(value = "/notice-files", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadedNoticeFile upload(@RequestParam("file") MultipartFile file) throws IOException {
        return UploadedNoticeFile.of(files.upload(CurrentUser.require(), UploadBytes.read(file)));
    }

    /** Only an own file that no notice uses. */
    @DeleteMapping("/notice-files/{fileId}")
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discard(@PathVariable UUID fileId) {
        files.discard(CurrentUser.require(), fileId);
    }

    @GetMapping("/notices/{id}/files/{fileId}")
    @PreAuthorize("hasAuthority('NOTICES_VIEW')")
    @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> download(@PathVariable UUID id, @PathVariable UUID fileId) {
        Download d = files.download(CurrentUser.require(), id, fileId);
        return FileResponses.attachment(d.content().bytes(), d.fileName(), MediaType.parseMediaType(d.content().contentType()));
    }

    /** In every status, also of a withdrawn notice (AC-3.7). */
    @DeleteMapping("/notices/{id}/files/{fileId}")
    @PreAuthorize("hasAuthority('NOTICES_MANAGE')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable UUID id, @PathVariable UUID fileId, @RequestParam Long version) {
        commands.removeFile(CurrentUser.require(), id, fileId, version);
    }
}
