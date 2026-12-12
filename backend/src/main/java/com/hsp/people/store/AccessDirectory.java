package com.hsp.people.store;

import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Permission;
import com.hsp.common.security.Role;
import com.hsp.common.security.RolePermissions;
import com.hsp.people.entity.MemberStatus;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Who may log in and with what rights, read across all societies, because the society is not known before the login
 * (ADR-007). Two reads and one write; nothing else works across societies.
 *
 * <p>Direct SQL ignores the soft-delete filter of the entities, so every query checks {@code deleted_at} of the person,
 * the membership and the society itself (AC-6.8, trap 2). Time always comes from the caller's Clock (trap 3).
 */
@Component
public class AccessDirectory {

    /** One person's access as it is right now. */
    public record Access(UUID personId, UUID memberId, UUID societyId, Set<Role> roles, MemberStatus status) {

        /** An invited person has only profile and logout until the welcome step (AC-5.6). */
        public Set<Permission> permissions() {
            return status == MemberStatus.INVITED ? RolePermissions.beforeWelcome() : RolePermissions.of(roles);
        }
    }

    private static final String SELECT = """
            select p.id as person_id, m.id as member_id, m.society_id, m.roles, m.status
            from society_member m
            join person p on p.id = m.person_id
            join society s on s.id = m.society_id
            where m.deleted_at is null and p.deleted_at is null and s.deleted_at is null
              and (m.status = 'ACTIVE' or (m.status = 'INVITED' and m.invite_expires_at > :now))
            """;

    private final JdbcClient jdbc;

    public AccessDirectory(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The person behind a mobile number who may log in right now, if there is one (BR-3). */
    public Optional<Access> findByMobile(MobileNumber mobile, Instant now) {
        return jdbc.sql(SELECT + " and p.mobile = :mobile")
                .param("now", Timestamp.from(now)).param("mobile", mobile.e164())
                .query(AccessDirectory::map).optional();
    }

    /** The access of one membership, checked again with every request (BR-9). Empty = no longer allowed. */
    public Optional<Access> loadAccess(UUID memberId, Instant now) {
        return jdbc.sql(SELECT + " and m.id = :id")
                .param("now", Timestamp.from(now)).param("id", memberId)
                .query(AccessDirectory::map).optional();
    }

    /**
     * Writes the login times by direct SQL without a version change: a login must not break an open edit form, and an
     * edit must not undo the login time (design 5.5).
     */
    public void recordLogin(UUID memberId, Instant now) {
        jdbc.sql("""
                update society_member set first_login_at = coalesce(first_login_at, :now), last_login_at = :now
                where id = :id and deleted_at is null
                """)
                .param("now", Timestamp.from(now)).param("id", memberId).update();
    }

    private static Access map(ResultSet rs, int row) throws SQLException {
        Set<Role> roles = EnumSet.noneOf(Role.class);
        Array array = rs.getArray("roles");
        for (Object o : (Object[]) array.getArray()) {
            roles.add(Role.valueOf((String) o));
        }
        return new Access(rs.getObject("person_id", UUID.class), rs.getObject("member_id", UUID.class),
                rs.getObject("society_id", UUID.class), roles, MemberStatus.valueOf(rs.getString("status")));
    }
}
