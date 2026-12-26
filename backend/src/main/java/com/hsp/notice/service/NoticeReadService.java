package com.hsp.notice.service;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.paging.PageQuery;
import com.hsp.common.paging.PageResponse;
import com.hsp.common.security.CurrentUser;
import com.hsp.notice.dto.NoticeReadCount;
import com.hsp.notice.dto.NoticeReadFilter;
import com.hsp.notice.dto.NoticeReadRow;
import com.hsp.notice.dto.NoticeReadSummary;
import com.hsp.notice.dto.NoticeReaderRelation;
import com.hsp.notice.entity.Notice;
import com.hsp.notice.entity.NoticeRead;
import com.hsp.notice.repository.NoticeReadRepository;
import com.hsp.notice.repository.NoticeReadRepository.ReadCount;
import com.hsp.notice.repository.NoticeReadRepository.Receipt;
import com.hsp.notice.service.NoticeReaders.Reader;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** The read receipts (F-008 US-11). Nothing here is logged or audited: who read what is personal data (AC-11.10). */
@Service
public class NoticeReadService {

    private static final Comparator<Line> BY_NAME = Comparator.comparing((Line l) -> l.reader().name(), String.CASE_INSENSITIVE_ORDER).thenComparing(l -> l.reader().memberId());

    private final NoticeReadRepository reads;
    private final NoticeVisibility visibility;
    private final NoticeReaders readers;
    private final AdvisoryLock locks;

    public NoticeReadService(NoticeReadRepository reads, NoticeVisibility visibility, NoticeReaders readers, AdvisoryLock locks) {
        this.reads = reads;
        this.visibility = visibility;
        this.readers = readers;
        this.locks = locks;
    }

    /**
     * The person opened the live notice. The first time makes the receipt, the first time after a content change moves its last time, every other
     * time writes nothing and takes no lock. Two devices at once make one receipt with the earlier time (AC-11.8). What counts is the content
     * version of {@code notice} as this person gets it, never a time (B-071).
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(Notice notice, UUID memberId, Instant now) {
        long shown = notice.getContentVersion();
        Long seen = reads.shownVersion(notice.getId(), memberId).orElse(null);
        if (seen != null && seen >= shown) {
            return;
        }
        locks.lock("notice-read:" + notice.getId() + ":" + memberId);
        NoticeRead known = reads.findByNoticeIdAndMemberId(notice.getId(), memberId).orElse(null);
        if (known == null) {
            reads.save(new NoticeRead(notice.getId(), memberId, shown, now));
        } else if (known.getContentVersion() < shown) {
            known.readAgain(shown, now);
        }
    }

    /** AC-11.1: the readers of the society as they are now, and their flats. */
    @Transactional(readOnly = true)
    public NoticeReadSummary summary(CurrentUser caller, UUID noticeId) {
        List<Line> lines = lines(published(caller, noticeId));
        Set<String> flats = new HashSet<>();
        Set<String> flatsRead = new HashSet<>();
        for (Line l : lines) {
            flats.addAll(l.reader().flats());
            if (l.isRead()) {
                flatsRead.addAll(l.reader().flats());
            }
        }
        return new NoticeReadSummary(lines.size(), (int) lines.stream().filter(Line::isRead).count(), (int) lines.stream().filter(Line::beforeLastUpdate).count(), flats.size(), flatsRead.size());
    }

    /**
     * AC-11.2: one row per reader, by name.
     *
     * @param q 2 to 100 characters in the name or in a flat label, in any case; blank = absent
     */
    @Transactional(readOnly = true)
    public PageResponse<NoticeReadRow> list(CurrentUser caller, UUID noticeId, NoticeReadFilter show, String q, PageQuery page) {
        String search = NoticeRules.requireSearch(q);
        String wanted = search == null ? "" : search.toLowerCase(Locale.ROOT);
        List<Line> found = lines(published(caller, noticeId)).stream().filter(l -> switch (show) {
            case ALL -> true;
            case READ -> l.isRead();
            case NOT_READ -> !l.isRead();
            case READ_BEFORE_UPDATE -> l.beforeLastUpdate();
        }).filter(l -> l.matches(wanted)).sorted(BY_NAME).toList();
        List<NoticeReadRow> rows = found.stream().skip((long) page.page() * page.size()).limit(page.size()).map(Line::row).toList();
        return new PageResponse<>(rows, page.page(), page.size(), found.size());
    }

    /** AC-7.1: for one page of the list of all notices, in one query whatever the number of notices; never called for a draft. */
    @Transactional(readOnly = true)
    public Map<UUID, NoticeReadCount> readCounts(Collection<UUID> noticeIds) {
        if (noticeIds.isEmpty()) {
            return Map.of();
        }
        List<UUID> people = readers.all().stream().map(Reader::memberId).toList();
        Map<UUID, Long> read = people.isEmpty() ? Map.of() : reads.counts(noticeIds, people).stream().collect(Collectors.toMap(ReadCount::noticeId, ReadCount::read));
        return noticeIds.stream().collect(Collectors.toMap(id -> id, id -> new NoticeReadCount(read.getOrDefault(id, 0L).intValue(), people.size())));
    }

    /** One rule for every door (C-1): 404 for what the caller may not see; a draft has no read receipts (AC-11.7). */
    private Notice published(CurrentUser caller, UUID noticeId) {
        Notice n = visibility.find(caller, noticeId);
        if (n.getPublishedAt() == null) {
            throw new HspException(ErrorCode.NOTICE_NOT_PUBLISHED, "A draft has no read receipts");
        }
        return n;
    }

    /** The readers of now, each with the own receipt; a receipt of somebody who is no reader any more is dropped (AC-11.5). */
    private List<Line> lines(Notice n) {
        Map<UUID, Receipt> receipts = reads.receipts(n.getId()).stream().collect(Collectors.toMap(Receipt::memberId, r -> r));
        return readers.all().stream().map(r -> new Line(r, receipts.get(r.memberId()), n.getContentVersion())).toList();
    }

    /** @param receipt null = not read */
    private record Line(Reader reader, Receipt receipt, long contentVersion) {

        boolean isRead() {
            return receipt != null;
        }

        boolean beforeLastUpdate() {
            return receipt != null && receipt.contentVersion() < contentVersion;
        }

        boolean matches(String lowerCase) {
            return Stream.concat(Stream.of(reader.name()), reader.flats().stream()).anyMatch(s -> s.toLowerCase(Locale.ROOT).contains(lowerCase));
        }

        NoticeReadRow row() {
            return new NoticeReadRow(reader.memberId(), reader.name(), reader.flats(), relations(), receipt == null ? null : receipt.firstReadAt(), beforeLastUpdate());
        }

        /** The resident roles of a person with a flat; every other role is one of the committee. */
        private List<NoticeReaderRelation> relations() {
            return reader.roles().stream().filter(r -> !r.isResident() || !reader.flats().isEmpty())
                    .map(r -> r.isResident() ? NoticeReaderRelation.valueOf(r.name()) : NoticeReaderRelation.COMMITTEE).distinct().sorted().toList();
        }
    }
}
