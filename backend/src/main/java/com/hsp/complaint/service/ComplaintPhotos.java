package com.hsp.complaint.service;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.storage.FileContent;
import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.FilePolicy;
import com.hsp.common.storage.FileStorageService;
import com.hsp.common.storage.OwnerRef;
import com.hsp.common.storage.StoredFileInfo;
import com.hsp.complaint.dto.ComplaintForm;
import com.hsp.complaint.dto.ResidentPhoto;
import com.hsp.complaint.entity.Complaint;
import com.hsp.complaint.entity.ComplaintPhoto;
import com.hsp.complaint.entity.EntryAudience;
import com.hsp.complaint.entity.RemovedHow;
import com.hsp.complaint.repository.ComplaintPhotoRepository;
import com.hsp.complaint.service.ComplaintVisibility.View;
import com.hsp.complaint.store.ComplaintStore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;

/**
 * The photos of complaints (F-009 US-3, C-3) on top of the file store: JPEG and PNG only, never a PDF (BR-10). {@link #upload} and {@link #download} call the
 * storage, so this class has no transaction of its own.
 *
 * <p>Who may open a photo: {@link ComplaintVisibility} for the complaint, then the row of {@code complaint_photo}, which must name exactly this complaint. In the
 * view of the raiser the photo of an internal note is found by no read, so it is answered like an id that never existed (AC-5.11).
 */
@Service
public class ComplaintPhotos {

    /** BR-10. One purpose, so that the 20 files a person may have waiting are counted together. */
    static final FilePolicy OF_A_COMPLAINT = policy(ComplaintForm.MAX_PHOTOS);
    static final String COMPLAINT = "COMPLAINT";
    static final String ENTRY = "COMPLAINT_ENTRY";

    /** A photo with the name made for its download: {@code complaint-C-1042-1.jpg} (AC-3.8). */
    public record Download(FileContent content, String fileName) {}

    /** The photos of one complaint, sorted by where they belong. */
    record Places(List<ResidentPhoto> ofComplaint, Map<UUID, List<ResidentPhoto>> ofEntries) {

        List<ResidentPhoto> of(UUID entry) {
            return ofEntries.getOrDefault(entry, List.of());
        }
    }

    private final FileStorageService storage;
    private final ComplaintVisibility visibility;
    private final ComplaintPhotoRepository photos;
    private final ComplaintStore store;

    ComplaintPhotos(FileStorageService storage, ComplaintVisibility visibility, ComplaintPhotoRepository photos, ComplaintStore store) {
        this.storage = storage;
        this.visibility = visibility;
        this.photos = photos;
        this.store = store;
    }

    private static FilePolicy policy(int maxPerOwner) {
        return FilePolicy.of("COMPLAINT_PHOTO").kinds(FileKind.JPEG, FileKind.PNG).maxBytes(5 * 1024 * 1024).maxPerOwner(maxPerOwner).maxPixels(50_000_000).maxSide(2000).maxPendingPerUploader(20)
                .build();
    }

    /** AC-3.13: the person is asked first, so whoever may not upload learns nothing about the file. */
    public StoredFileInfo upload(CurrentUser caller, byte[] bytes) {
        visibility.requireMayUpload(caller);
        return storage.upload(OF_A_COMPLAINT, caller, bytes);
    }

    /** Takes back an own photo that nothing uses; any other id is not found. */
    public void discard(CurrentUser caller, UUID photoId) {
        visibility.requireEitherPermission(caller);
        storage.discard(OF_A_COMPLAINT, caller, photoId);
    }

    /** The complaint first, as the caller may see it at this moment; then the photo, by the rule of what it belongs to (AC-5.11, AC-5.12); only then the storage. */
    public Download download(CurrentUser caller, UUID complaintId, UUID photoId, View view) {
        Complaint c = visibility.find(caller, complaintId, view);
        ComplaintPhoto p = find(c, photoId, view).filter(x -> x.getRemovedAt() == null).orElseThrow(ComplaintPhotos::notFound);
        FileContent content = storage.read(p.getEntryId() == null ? OwnerRef.of(COMPLAINT, c.getId()) : OwnerRef.of(ENTRY, p.getEntryId()), photoId);
        String of = p.getEntryId() == null ? "" : "comment-"; // the place within that comment: a number over all would count the photos of the notes (R-10)
        return new Download(content, "complaint-C-" + c.getNumber() + "-" + of + p.getPosition() + "." + p.getKind().extension());
    }

    /** Taken away ones too. */
    private Optional<ComplaintPhoto> find(Complaint c, UUID photoId, View view) {
        return view == View.HANDLER ? photos.anyPhoto(c.getId(), photoId) : photos.publicPhoto(c.getId(), photoId);
    }

    /** One answer for every reason. */
    private static HspException notFound() {
        return new HspException(ErrorCode.FILE_NOT_FOUND, "The complaint has no such photo for this caller");
    }

    /**
     * In the transaction of the save, after the complaint was stored: it gets these photos, in this order. All or nothing; a wrong id is {@code FILE_NOT_FOUND}
     * for every reason (AC-3.10).
     */
    void attach(Complaint c, List<UUID> photoIds, UUID me, Instant at) {
        if (photoIds.isEmpty()) {
            return;
        }
        OwnerRef owner = OwnerRef.of(COMPLAINT, c.getId());
        storage.attach(OF_A_COMPLAINT, owner, photoIds, me);
        for (StoredFileInfo f : storage.filesOf(owner)) {
            store.addPhoto(new ComplaintStore.PhotoRow(f.id(), c.getId(), null, EntryAudience.ALL, f.position(), f.kind(), me, at));
        }
        c.addPhotos(photoIds.size());
    }

    /**
     * What a view shows of these rows. The caller of this method has read them for his view; sizes are asked for the records of these rows only, so the work
     * for the raiser does not depend on photos he cannot see.
     */
    Places places(List<ComplaintPhoto> rows, UUID me) {
        Map<UUID, StoredFileInfo> there = Stream.concat(infos(COMPLAINT, rows, false), infos(ENTRY, rows, true)).collect(Collectors.toMap(StoredFileInfo::id, f -> f));
        Map<UUID, List<ResidentPhoto>> ofEntries = new HashMap<>();
        List<ResidentPhoto> ofComplaint = new ArrayList<>();
        for (ComplaintPhoto p : rows) {
            (p.getEntryId() == null ? ofComplaint : ofEntries.computeIfAbsent(p.getEntryId(), e -> new ArrayList<>())).add(place(p, there.get(p.getId()), me));
        }
        return new Places(ofComplaint, ofEntries);
    }

    private Stream<StoredFileInfo> infos(String type, Collection<ComplaintPhoto> rows, boolean ofEntries) {
        Set<UUID> owners = rows.stream().filter(p -> p.getRemovedAt() == null && (p.getEntryId() != null) == ofEntries).map(p -> ofEntries ? p.getEntryId() : p.getComplaintId())
                .collect(Collectors.toSet());
        return storage.filesOf(type, owners).stream();
    }

    private static ResidentPhoto place(ComplaintPhoto p, StoredFileInfo file, UUID me) {
        boolean mine = p.getUploadedByMemberId().equals(me);
        if (p.getRemovedAt() != null) {
            return new ResidentPhoto(null, p.getPosition(), null, null, null, p.getRemovedHow() == RemovedHow.RETENTION ? ResidentPhoto.State.EXPIRED : ResidentPhoto.State.REMOVED, mine);
        }
        return new ResidentPhoto(p.getId(), p.getPosition(), p.getKind(), file == null ? null : file.width(), file == null ? null : file.height(), ResidentPhoto.State.THERE, mine);
    }
}
