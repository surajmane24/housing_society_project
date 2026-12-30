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
import java.util.Collection;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/**
 * Who may log in and with what rights, read across all societies, because the society is not known before the login
 * (ADR-007). Since F-024 (ADR-012) every statement of this class calls an owner-owned function of the schema `hsp_rls`: these are the only cross-society reads, and each returns only what its answer needs.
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

    /**
     * The one person who may log in with a number, and what the code mail needs (F-025 design 5.4). {@code email} is as stored: null or blank
     * when there is none, and it may be an old one that breaks the format rule; {@code emailConfirmed}: he confirmed it. Nothing of it goes to a log.
     */
    public record LoginAccess(Access access, String personName, String language, String email, boolean emailConfirmed, String societyName) {

        @Override
        public String toString() {
            return "LoginAccess[" + access.memberId() + ", " + access.status() + "]";
        }
    }

    private final JdbcClient jdbc;

    public AccessDirectory(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The person behind a mobile number who may log in right now, if there is one (BR-3), with the address of his code. */
    public Optional<LoginAccess> findForLogin(MobileNumber mobile, Instant now) {
        return jdbc.sql("""
                select person_id, member_id, society_id, roles, status, person_name, language, email, email_confirmed, society_name
                from hsp_rls.login_by_mobile(:mobile, :now)
                """).param("now", Timestamp.from(now)).param("mobile", mobile.e164())
                .query((rs, row) -> new LoginAccess(map(rs, row), rs.getString("person_name"), rs.getString("language"), rs.getString("email"),
                        rs.getBoolean("email_confirmed"), rs.getString("society_name"))).optional();
    }

    /** A login with a mailed code proves the mailbox (AC-5.2): true when the address was confirmed now; false when it was already, or changed. */
    public boolean confirmLoginEmail(UUID personId, String email) {
        return jdbc.sql("select hsp_rls.confirm_login_email(:id, :email)").param("id", personId).param("email", email)
                .query(Integer.class).single() == 1;
    }

    /** The access of one membership, checked again with every request (BR-9). Empty = no longer allowed. */
    public Optional<Access> loadAccess(UUID memberId, Instant now) {
        return jdbc.sql("select person_id, member_id, society_id, roles, status from hsp_rls.access_by_member(:id, :now)")
                .param("now", Timestamp.from(now)).param("id", memberId)
                .query(AccessDirectory::map).optional();
    }

    /**
     * Writes the login times by direct SQL without a version change: a login must not break an open edit form, and an
     * edit must not undo the login time (design 5.5). False when the member was deactivated a moment ago.
     */
    public boolean recordLogin(UUID memberId) {
        // B-026: the time is the database's own (transaction start); only ACTIVE or INVITED members change.
        // A function that returns a count: a void function would give a row without a value (F-024 spike)
        return jdbc.sql("select hsp_rls.record_login(:id)").param("id", memberId).query(Integer.class).single() == 1;
    }

    /** True when the number belongs to any person of any society (F-024 X-5, X-7); the answer is only yes or no. */
    public boolean mobileInUse(MobileNumber mobile) {
        return Boolean.TRUE.equals(jdbc.sql("select hsp_rls.mobile_in_use(:m)").param("m", mobile.e164()).query(Boolean.class).single());
    }

    /** Which of these numbers (E.164, at most 1000) belong to anyone in HSP; only the numbers (F-024 X-6). */
    public Set<String> mobilesInUse(Collection<String> e164) {
        if (e164.isEmpty()) {
            return Set.of();
        }
        if (e164.size() > 1000) {
            throw new IllegalArgumentException("At most 1000 numbers per call");
        }
        return jdbc.sql("select hsp_rls.mobiles_in_use(:m)").param("m", e164.toArray(String[]::new))
                .query(String.class).set();
    }

    /** The society of the person with this number, for the operator command change-mobile (F-024 X-7). */
    public Optional<UUID> societyOfMobile(MobileNumber mobile) {
        return jdbc.sql("select s from hsp_rls.society_of_mobile(:m) s where s is not null").param("m", mobile.e164())
                .query(UUID.class).optional();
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

    /** F-025 AC-7.7: only two numbers, of all societies together. */
    public record LoginEmailReport(long peopleWithoutAddress, long societiesWithoutAdmin) {}

    /** How many invited or active people have no usable address, and in how many societies that is so for every Society Admin (V31). */
    public LoginEmailReport loginEmailReport() {
        return jdbc.sql("SELECT people_without, societies_without_admin FROM hsp_rls.login_email_report()")
                .query((rs, n) -> new LoginEmailReport(rs.getLong(1), rs.getLong(2))).single();
    }
}
