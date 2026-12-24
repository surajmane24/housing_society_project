package com.hsp.notice.service;

import com.hsp.common.security.CurrentUser;
import com.hsp.common.storage.AttachResult;
import com.hsp.common.storage.FileContent;
import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.FilePolicy;
import com.hsp.common.storage.FileStorageService;
import com.hsp.common.storage.OwnerRef;
import com.hsp.common.storage.StoredFileInfo;
import com.hsp.common.time.BusinessTime;
import com.hsp.notice.dto.NoticeForm;
import com.hsp.notice.entity.Notice;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;

/**
 * The pictures and PDFs of notices (F-008 US-3) on top of the file store. {@link #upload} and {@link #download} call the storage, so this
 * class has no transaction of its own. Only a manager uploads ({@code NOTICES_MANAGE} at the endpoint); who may read a file is the rule of its
 * notice: {@link NoticeVisibility}, asked at every download before the file is looked at (US-10).
 */
@Service
public class NoticeFiles {

    /** BR-9. */
    public static final FilePolicy FILES = FilePolicy.of("NOTICE_FILE").kinds(FileKind.JPEG, FileKind.PNG, FileKind.PDF)
            .maxBytes(5 * 1024 * 1024).maxPerOwner(NoticeForm.MAX_FILES).maxPixels(50_000_000).maxSide(2000).maxPendingPerUploader(20).build();
    public static final String OWNER_TYPE = "NOTICE";

    /** A file with the name made for its download: {@code notice-2026-12-24-1.pdf} (AC-3.4). */
    public record Download(FileContent content, String fileName) {}

    /** What the feed says about the files of a notice (AC-8.1). */
    record Counts(int pictures, int pdfs) {

        int all() {
            return pictures + pdfs;
        }
    }

    private final FileStorageService storage;
    private final NoticeVisibility visibility;

    public NoticeFiles(FileStorageService storage, NoticeVisibility visibility) {
        this.storage = storage;
        this.visibility = visibility;
    }

    public StoredFileInfo upload(CurrentUser caller, byte[] bytes) {
        return storage.upload(FILES, caller, bytes);
    }

    /** Takes back an own file that no notice uses; any other id is not found. */
    public void discard(CurrentUser caller, UUID fileId) {
        storage.discard(FILES, caller, fileId);
    }

    /** The notice first, as the caller may see it at this moment; then the file, which must belong to exactly this notice (AC-10.5, 10.8, 10.9). */
    public Download download(CurrentUser caller, UUID noticeId, UUID fileId) {
        Notice n = visibility.find(caller, noticeId);
        FileContent c = storage.read(owner(noticeId), fileId);
        Instant day = n.getPublishedAt() == null ? n.getCreatedAt() : n.getPublishedAt();
        return new Download(c, "notice-" + day.atZone(BusinessTime.ASIA_KOLKATA).toLocalDate() + "-" + c.info().position() + "." + c.info().kind().extension());
    }

    /** In the transaction of the save, under {@link NoticeLock}: the notice has exactly these files afterwards. */
    AttachResult attach(Notice n, List<UUID> fileIds, UUID memberId) {
        return storage.attach(FILES, owner(n.getId()), fileIds, memberId);
    }

    List<StoredFileInfo> of(Notice n) {
        return storage.filesOf(owner(n.getId()));
    }

    /** One query for a page of a list; every id has an entry. */
    Map<UUID, Counts> counts(Collection<UUID> noticeIds) {
        return storage.countsByKind(OWNER_TYPE, noticeIds).entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, e -> {
            int all = e.getValue().values().stream().mapToInt(Integer::intValue).sum();
            int pdfs = e.getValue().getOrDefault(FileKind.PDF, 0);
            return new Counts(all - pdfs, pdfs);
        }));
    }

    private static OwnerRef owner(UUID noticeId) {
        return OwnerRef.of(OWNER_TYPE, noticeId);
    }
}
