package com.hsp.complaint;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.PushTest;
import com.hsp.notification.delivery.RecordingPushSender;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

/** What the tests of the messages about complaints share: real pushes to phones, the hour of the day, and what each person got. It is noon unless a test says otherwise. */
@PushTest
abstract class ComplaintMessageSupport extends ComplaintApiSupport {

    protected static final String INBOX = "/api/v1/me/inbox-items";

    @Autowired protected NotificationTestSupport nts;
    @Autowired protected RecordingPushSender phones;

    @BeforeEach
    void noon() {
        phones.reset();
        at(LocalTime.NOON);
    }

    @AfterEach
    void noPushes() {
        phones.reset();
    }

    /** Today at this time in India; {@link #again} is needed afterwards. */
    protected void at(LocalTime time) {
        PushTest.Clock.at(clock, time);
    }

    protected LoggedIn withPhone(LoggedIn who) throws Exception {
        send(login.login(who.member(), "MOBILE"), put("/api/v1/me/devices/" + UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"platform\":\"ANDROID\",\"pushToken\":\"tok-" + UUID.randomUUID() + "\",\"appLanguage\":\"en\"}")).andExpect(status().isNoContent());
        return who;
    }

    /** A Committee member of the society with a phone. */
    protected LoggedIn committee(LoggedIn of, String name) throws Exception {
        return withPhone(person(of, name, Role.COMMITTEE_MEMBER));
    }

    protected LoggedIn admin(LoggedIn of, String name) throws Exception {
        return withPhone(person(of, name, Role.SOCIETY_ADMIN));
    }

    protected LoggedIn residentWithPhone(LoggedIn of, String name) throws Exception {
        return withPhone(owner(of, name));
    }

    protected String raised(LoggedIn raiser, Object... changes) throws Exception {
        return read(raise(raiser, form(null, changes)).andExpect(status().isCreated()), "$.id");
    }

    protected void comment(LoggedIn raiser, Object id, String text) throws Exception {
        step(raiser, MINE, id, "comments", UUID.randomUUID(), Map.of("text", text)).andExpect(status().isCreated());
    }

    protected void reply(LoggedIn handler, Object id, String text) throws Exception {
        step(handler, ALL, id, "entries", UUID.randomUUID(), Map.of("text", text, "kind", "REPLY")).andExpect(status().isCreated());
    }

    protected void note(LoggedIn handler, Object id, String text) throws Exception {
        step(handler, ALL, id, "entries", UUID.randomUUID(), Map.of("text", text)).andExpect(status().isCreated());
    }

    /** Makes the messages and sends what is due, as the worker does. */
    protected void process(LoggedIn of) {
        nts.process(of.society().getId());
    }

    /** The titles of his Inbox items, oldest first. */
    protected List<String> inbox(LoggedIn who) {
        return db.queryForList("select title from inbox_item where recipient_member_id = ? order by created_at, id", String.class, who.member().getId());
    }

    /** What his phones showed, oldest first: title and body. */
    protected List<String> pushes(LoggedIn who) {
        return phones.sentTo(who.member().getId()).stream().map(p -> p.title() + " | " + p.body()).toList();
    }

    protected List<Map<String, Object>> deliveries(LoggedIn who) {
        return nts.deliveriesOf(who.member().getId());
    }

    /** The requests of the society of this type. */
    protected int requests(LoggedIn of, String type) {
        return db.queryForObject("select count(*) from notification_request where society_id = ? and type = ?", Integer.class, of.society().getId(), type);
    }

    protected String number(Object id) {
        return "C-" + row(id).get("number");
    }

    protected void roles(LoggedIn who, String roles) {
        db.update("update society_member set roles = ?::varchar[] where id = ?", "{" + roles + "}", who.member().getId());
    }

    protected void deactivate(LoggedIn who) {
        db.update("update society_member set status = 'DEACTIVATED' where id = ?", who.member().getId());
    }

    /** "Open" as the person sees it in the inbox, of his newest item. */
    protected boolean canOpen(LoggedIn who) throws Exception {
        return read(fetch(again(who), INBOX + "/" + nts.inboxOf(who.member().getId()).getFirst().get("id")).andExpect(status().isOk()), "$.source.available");
    }
}
