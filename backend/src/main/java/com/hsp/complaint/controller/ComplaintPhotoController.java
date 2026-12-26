package com.hsp.complaint.controller;

import com.hsp.common.security.CurrentUser;
import com.hsp.common.web.FileResponses;
import com.hsp.common.web.UploadBytes;
import com.hsp.complaint.dto.UploadedComplaintPhoto;
import com.hsp.complaint.service.ComplaintPhotos;
import com.hsp.complaint.service.ComplaintPhotos.Download;
import com.hsp.complaint.service.ComplaintRemovalService;
import com.hsp.complaint.service.ComplaintVisibility.View;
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
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * The photos of complaints (F-009 design 3.1: U1, U2, R9, R10, H12): one photo per upload, attached by id with the complaint, comment or note. The name and the type the
 * browser sends are never read. A photo is only ever sent as a download, and the rule of its record is asked at every request (AC-5.11).
 */
@RestController
@RequestMapping("/api/v1")
public class ComplaintPhotoController {

    private final ComplaintPhotos photos;
    private final ComplaintRemovalService removals;

    public ComplaintPhotoController(ComplaintPhotos photos, ComplaintRemovalService removals) {
        this.photos = photos;
        this.removals = removals;
    }

    // An upload is for two permissions, and an annotation names exactly one (ADR-007): it asks for a login, and ComplaintVisibility.requireMayUpload and
    // requireEitherPermission refuse everybody else before the file is looked at. ComplaintPermissionMatrixIT holds both to that, role by role.

    /** Handlers, and residents with a current flat (AC-3.13). */
    @PostMapping(value = "/complaint-photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    @ResponseStatus(HttpStatus.CREATED)
    public UploadedComplaintPhoto uploadPhoto(@RequestParam("file") MultipartFile file) throws IOException {
        return UploadedComplaintPhoto.of(photos.upload(CurrentUser.require(), UploadBytes.read(file)));
    }

    /** Only an own photo that nothing uses. */
    @DeleteMapping("/complaint-photos/{fileId}")
    @PreAuthorize("hasAuthority('PROFILE_OWN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void discardPhoto(@PathVariable UUID fileId) {
        photos.discard(CurrentUser.require(), fileId);
    }

    /** The raiser: a photo of an internal note is "not found". */
    @GetMapping("/my-complaints/{id}/photos/{photoId}")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> photoOfMine(@PathVariable UUID id, @PathVariable UUID photoId) {
        return answer(photos.download(CurrentUser.require(), id, photoId, View.RAISER));
    }

    /** The raiser takes a photo away that he attached himself, while the complaint is not closed (AC-11.3); handlers do it with the removals of the complaint. */
    @DeleteMapping("/my-complaints/{id}/photos/{photoId}")
    @PreAuthorize("hasAuthority('COMPLAINTS_OWN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeOwnPhoto(@PathVariable UUID id, @PathVariable UUID photoId, @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        removals.removeOwnPhoto(CurrentUser.require(), id, photoId, idempotencyKey);
    }

    @GetMapping("/complaints/{id}/photos/{photoId}")
    @PreAuthorize("hasAuthority('COMPLAINTS_MANAGE')")
    @ApiResponse(responseCode = "200", content = @Content(mediaType = "application/octet-stream", schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> photo(@PathVariable UUID id, @PathVariable UUID photoId) {
        return answer(photos.download(CurrentUser.require(), id, photoId, View.HANDLER));
    }

    private static ResponseEntity<byte[]> answer(Download d) {
        return FileResponses.attachment(d.content().bytes(), d.fileName(), MediaType.parseMediaType(d.content().contentType()));
    }
}
