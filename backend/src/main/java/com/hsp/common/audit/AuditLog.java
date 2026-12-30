package com.hsp.common.audit;

import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.OperatorAuthentication;
import com.hsp.common.web.RequestIdFilter;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.slf4j.MDC;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Appends one row to {@code audit_log} (V4, append-only in the database). The actor is the logged-in person, the
 * {@code operator}, or {@code system}. Call it in the same transaction as the change it describes, so both are saved
 * or both are not. Never put a code, a token or a full mobile number into {@code detail} (AC-8.4).
 *
 * <p>On the approved list of direct SQL (ADR-007).
 */
@Component
public class AuditLog {

    /** The thing the event is about, e.g. a member. */
    public record Target(String type, UUID id) {}

    private final JdbcClient jdbc;
    private final Clock clock;
    private final JsonMapper json;

    public AuditLog(JdbcClient jdbc, Clock clock, JsonMapper json) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.json = json;
    }

    /** @return the id of the row */
    public UUID record(AuditAction action, UUID societyId, Target target, Map<String, ?> detail) {
        return record(action, societyId, target, detail, currentActor());
    }

    /** For events where nobody is logged in yet, e.g. a login: the actor is named by the caller. */
    public UUID record(AuditAction action, UUID societyId, Target target, Map<String, ?> detail, String actor) {
        UUID id = UUID.randomUUID();
        String detailJson = detail == null || detail.isEmpty() ? null : json.writeValueAsString(detail);
        jdbc.sql("""
                insert into audit_log (id, occurred_at, society_id, action, actor, target_type, target_id, request_id, detail)
                values (:id, :at, :society, :action, :actor, :targetType, :targetId, :requestId, cast(:detail as jsonb))
                """)
                .param("id", id)
                .param("at", java.sql.Timestamp.from(clock.instant()))
                .param("society", societyId)
                .param("action", action.name())
                .param("actor", actor)
                .param("targetType", target == null ? null : target.type())
                .param("targetId", target == null ? null : target.id())
                .param("requestId", MDC.get(RequestIdFilter.MDC_KEY))
                .param("detail", detailJson)
                .update();
        return id;
    }

    /** Person id, {@code operator} or {@code system}: the same text goes into the audit columns of every entity. */
    public static String currentActor() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null) {
            return "system";
        }
        if (a.getPrincipal() instanceof CurrentUser user) {
            return user.personId().toString();
        }
        if (a instanceof OperatorAuthentication) {
            return OperatorAuthentication.NAME;
        }
        return "system";
    }
}
