package com.hsp.common.audit;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The two questions the application may ask {@code audit_log}, which it can otherwise only write (B-096; ADR-012 amendment 2026-12-28): two narrow functions
 * for a member of the bound society. In the caller's transaction, because the society is bound to it: without one both would say "nothing". On the approved list of direct SQL (ADR-007).
 */
@Component
public class AuditTrail {

    /**
     * A change of a login address or number that somebody else made. No address, no number.
     *
     * @param id the row of the change, as {@link AuditLog#record} gave it back
     * @param ofNumber the mobile number; else the login address
     * @param byMember who did it; null for the platform operator
     */
    public record LoginChange(UUID id, boolean ofNumber, UUID byMember, boolean byOperator) {}

    private final JdbcClient jdbc;

    public AuditTrail(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Did a change of roles since this time take one of these roles away from the member, leave it or give it to him? The roles he has now are not looked at. */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean hadRoleSince(UUID memberId, Collection<String> roles, Instant since) {
        return jdbc.sql("select hsp_rls.member_had_role_since(:member, :roles, :since)").param("member", memberId).param("roles", roles.toArray(String[]::new))
                .param("since", Timestamp.from(since)).query(Boolean.class).single();
    }

    /** Oldest first. */
    @Transactional(propagation = Propagation.MANDATORY)
    public List<LoginChange> loginChangesByOthers(UUID memberId, Instant since) {
        return jdbc.sql("select change_id, of_number, by_member, by_operator from hsp_rls.login_changes_by_others(:member, :since)").param("member", memberId)
                .param("since", Timestamp.from(since)).query((rs, i) -> new LoginChange(rs.getObject("change_id", UUID.class), rs.getBoolean("of_number"),
                        rs.getObject("by_member", UUID.class), rs.getBoolean("by_operator"))).list();
    }
}
