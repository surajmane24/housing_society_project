package com.hsp.common.limit;

import com.hsp.common.error.HspException;
import com.hsp.common.error.RefusalRecords;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.time.Instant;
import java.sql.Timestamp;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;

/** What this or another server counted for a person ({@code action_attempt}), written and read as the owner of the table. */
public final class LimitRows {

    private static final JdbcTemplate OWNER = OwnerJdbc.template();

    private LimitRows() {}

    public static void add(LoggedIn who, String action, int times, Instant at) {
        OWNER.update("insert into action_attempt (id, society_id, member_id, action, attempted_at) select gen_random_uuid(), ?, ?, ?, ? from generate_series(1, ?)",
                who.society().getId(), who.member().getId(), action, Timestamp.from(at), times);
    }

    public static void add(LoggedIn who, String action, int times, Instant now, Duration ago) {
        add(who, action, times, now.minus(ago));
    }

    public static int counted(LoggedIn who, String action) {
        return OWNER.queryForObject("select count(*) from action_attempt where member_id = ? and action = ?", Integer.class, who.member().getId(), action);
    }

    /** The limits whose refusal is in the audit log of the society, one entry for each record. */
    public static List<String> recorded(UUID society) {
        return OWNER.queryForList("select detail ->> 'limit' from audit_log where society_id = ? and action = 'REQUEST_LIMIT_REACHED' order by 1", String.class, society);
    }

    /** What the error handler does after the transaction of a refused request. */
    public static void recordRefusal(HspException refusal) {
        RefusalRecords.write(refusal);
    }
}
