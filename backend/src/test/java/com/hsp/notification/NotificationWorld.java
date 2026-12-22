package com.hsp.notification;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.FlatApi;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * TEST ONLY: a society with an admin, wings and flats, and people linked to flats through the real F-003 endpoints, for the
 * notification tests. Links are ended and settings changed with the owner JDBC (set-up only, never the read a test asserts on).
 */
public final class NotificationWorld {

    public final TestLogin login;
    public final FlatApi api;
    public final LoggedIn admin;
    public final UUID society;
    public final String wing;
    private final JdbcTemplate owner = OwnerJdbc.template();

    public NotificationWorld(TestLogin login, MockMvc mvc) throws Exception {
        this.login = login;
        this.api = new FlatApi(mvc);
        this.admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        this.society = admin.society().getId();
        this.wing = api.wing(admin, "N" + UUID.randomUUID().toString().substring(0, 4).toUpperCase());
    }

    public UUID flat(String number) throws Exception {
        return UUID.fromString(api.flat(admin, wing, number));
    }

    public Member person(String name, Role... roles) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, Set.of(roles), MemberStatus.ACTIVE);
    }

    public Member invited(String name, Role role) {
        return login.member(admin.society(), TestLogin.randomMobile(), name, Set.of(role), MemberStatus.INVITED);
    }

    public LoggedIn as(Member m) {
        LoggedIn in = login.login(m, "WEB");
        return new LoggedIn(admin.society(), in.person(), in.member(), in.sessionId(), in.bearer());
    }

    public void owner(UUID flat, Member m) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/owners", "{\"person\":" + FlatApi.existing(m.getId()) + ",\"ownerSince\":\"2018-01-01\",\"flatVersion\":"
                + api.flatVersion(admin, flat.toString()) + "}").andExpect(status().isCreated());
    }

    public void tenant(UUID flat, Member m, String movedIn) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/tenancy", "{\"tenants\":[" + FlatApi.existing(m.getId()) + "],\"primaryIndex\":0,\"movedInOn\":\""
                + movedIn + "\",\"flatVersion\":" + api.flatVersion(admin, flat.toString()) + "}").andExpect(status().isCreated());
    }

    public void family(UUID flat, Member m) throws Exception {
        api.post(admin, "/api/v1/flats/" + flat + "/family", "{\"household\":\"OWNER\",\"person\":" + FlatApi.existing(m.getId())
                + ",\"familyRelation\":\"SPOUSE\"}").andExpect(status().isCreated());
    }

    /** Ends every current link of the member to the flat (set-up shortcut: as a sale or move-out would). */
    public void endLinks(UUID flat, Member m) {
        owner.update("update flat_link set moved_out_on = date '2026-01-01', end_reason = 'TRANSFER' where flat_id = ? and member_id = ? and moved_out_on is null", flat, m.getId());
    }

    public void setStatus(Member m, MemberStatus s) {
        owner.update("update society_member set status = ? where id = ?", s.name(), m.getId());
    }

    /** The society notification settings row (no row = the defaults). */
    public void settings(boolean tenantsIncluded, boolean residentBillPayment) {
        owner.update("delete from society_notification_settings where society_id = ?", society);
        owner.update("insert into society_notification_settings (id, society_id, created_at, created_by, updated_at, updated_by, tenants_included, "
                + "resident_bill_payment) values (?, ?, now(), 'test', now(), 'test', ?, ?)", UUID.randomUUID(), society, tenantsIncluded, residentBillPayment);
    }

    /** Set-up shortcut: the person of the member has a confirmed e-mail address (slice B makes it by the code). */
    public void confirmedEmail(Member m, String address) {
        owner.update("update person set email = ?, email_confirmed_at = now() where id = (select person_id from society_member where id = ?)", address, m.getId());
    }

    /** The language of the person of the member. */
    public void language(Member m, String language) {
        owner.update("update person set language = ? where id = (select person_id from society_member where id = ?)", language, m.getId());
    }

    /** A Preference row of the member (slice D makes it through the settings screen). */
    public void preference(Member m, String category, String channel, boolean enabled) {
        owner.update("insert into notification_preference (id, society_id, created_at, created_by, updated_at, updated_by, member_id, category, channel, "
                + "enabled) values (?, ?, now(), 'test', now(), 'test', ?, ?, ?, ?)", UUID.randomUUID(), society, m.getId(), category, channel, enabled);
    }
}
