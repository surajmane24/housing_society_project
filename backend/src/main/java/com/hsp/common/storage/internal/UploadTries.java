package com.hsp.common.storage.internal;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.limit.ActionLimit;
import com.hsp.common.limit.ActionLimiter;
import com.hsp.common.limit.LimitProperties;
import com.hsp.common.tenancy.SocietyContext;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * "60 uploads an hour" counts tries, not stored files (B-063, ADR-017 amendment C): one row of {@code upload_attempt} per try, committed
 * before anything looks at the file, so a refused picture counts like a stored one. One count per person over all purposes; the database is
 * the shared place for several servers. Only {@code FileStorageService.upload} takes a try, only {@link FilePurgeJob} cleans up. On the list
 * of direct SQL (ADR-007).
 */
@Component
public class UploadTries {

    /** Tries of one person in any 60 minutes, over all purposes. */
    public static final int MAX_PER_HOUR = 60;
    private static final Duration HOUR = Duration.ofHours(1);

    private final JdbcClient jdbc;
    private final AdvisoryLock locks;
    private final TransactionTemplate tx;
    private final Clock clock;

    private final ActionLimiter limiter;
    private final ActionLimit heavyPictures;

    public UploadTries(JdbcClient jdbc, AdvisoryLock locks, TransactionTemplate tx, Clock clock, ActionLimiter limiter, LimitProperties limits) {
        this.jdbc = jdbc;
        this.locks = locks;
        this.tx = tx;
        this.clock = clock;
        this.limiter = limiter;
        LimitProperties.Figures f = limits.of("heavy-picture");
        this.heavyPictures = new ActionLimit("heavy-picture", "HEAVY_PICTURE", "HEAVY_PICTURE_NOTED", AuditAction.REQUEST_LIMIT_REACHED, f.person(), f.personWindow(),
                ActionLimit.Scope.PERSON, "error.RATE_LIMITED.uploads");
    }

    /** The lock behind which the uploads of one person are counted, tries and unattached files alike. */
    public static String lockKey(UUID society, UUID member) {
        return "file-upload:" + society + ":" + member;
    }

    /**
     * Counts one try of this person and commits it. The caller must not have a transaction open, or a rollback would take the try back
     * ({@code FileStorageService.upload} refuses to run inside one).
     *
     * @throws HspException {@code RATE_LIMITED} for the 61st try; that one is not counted
     */
    public void take(UUID member) {
        UUID society = SocietyContext.require();
        tx.executeWithoutResult(status -> {
            locks.lock(lockKey(society, member));
            Instant now = clock.instant(); // after the lock: the tries of one server are in the order of their times
            List<Instant> times = jdbc.sql("""
                    select attempted_at from upload_attempt
                     where society_id = :society and member_id = :member and attempted_at > :after
                     order by attempted_at desc limit :most""")
                    .param("society", society).param("member", member).param("after", utc(now.minus(HOUR))).param("most", MAX_PER_HOUR)
                    .query((rs, i) -> rs.getObject(1, OffsetDateTime.class).toInstant()).list();
            if (times.size() >= MAX_PER_HOUR) {
                // there is room again when the oldest of the last 60 is an hour old
                long wait = Duration.between(now, times.getLast().plus(HOUR)).toSeconds() + 1;
                throw new HspException(ErrorCode.RATE_LIMITED, "Too many uploads in an hour").withDetail("error.RATE_LIMITED.uploads").with("retryAfterSeconds", wait);
            }
            jdbc.sql("insert into upload_attempt (id, society_id, member_id, attempted_at) values (:id, :society, :member, :now)")
                    .param("id", UUID.randomUUID()).param("society", society).param("member", member).param("now", utc(now)).update();
        });
    }

    /**
     * B-004 (AC-B004.9): no further picture for a person with 5 pictures in the last hour that ended at the time limit. PDFs are not touched.
     *
     * @throws HspException {@code RATE_LIMITED} with the time until the oldest of them is an hour old
     */
    public void requirePictureRoom(UUID member) {
        UUID society = SocietyContext.require();
        tx.executeWithoutResult(status -> limiter.requireRoom(society, member, heavyPictures));
    }

    /** Counts a picture that ended at the time limit; the caller holds the turn of the person ({@code UploadTurns}). */
    public void countAtTheTimeLimit(UUID member) {
        UUID society = SocietyContext.require();
        tx.executeWithoutResult(status -> limiter.count(society, member, heavyPictures));
    }

    /** Deletes the tries of all societies that are older than 24 hours; the age is fixed in the database function. */
    int purge() {
        return jdbc.sql("select hsp_rls.purge_upload_attempts()").query(Integer.class).single();
    }

    private static OffsetDateTime utc(Instant t) {
        return OffsetDateTime.ofInstant(t, ZoneOffset.UTC);
    }
}
