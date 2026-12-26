package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

/**
 * The table of AC-5.14 (design 10.3), person by person: each against a complaint about a flat and one about a common area, each in the four statuses, at every
 * address that gives a complaint or one of its photos, and at "Open" of an Inbox item about it (AC-14.10).
 */
class ComplaintVisibilityTableIT extends ComplaintApiSupport {

    private static final String TITLE = "Zebra crossing";
    private static final String COMMENT = "A comment for both";
    private static final String NOTE = "A note for the committee";

    /** Of each complaint: its own photo, that of a comment and that of a note. */
    private final Map<UUID, Map<String, UUID>> photos = new HashMap<>();

    /** What the resident addresses answer for one complaint. */
    private enum Own {
        SEES(200, 200),
        /** The list works, without this complaint. */
        LIST_WITHOUT_IT(200, 404),
        /** No resident with a current flat: no list at all. */
        REFUSED(403, 403),
        NOBODY(401, 401);

        private final int list;
        private final int one;

        Own(int list, int one) {
            this.list = list;
            this.one = one;
        }
    }

    /** The answer of the handler addresses. */
    private enum Handling {
        EVERYTHING,
        REFUSED,
        NOT_FOUND,
        NOBODY
    }

    private record Row(String who, LoggedIn person, Own flat, Own common, Handling handling) {}

    private int status(ResultActions answer) {
        return answer.andReturn().getResponse().getStatus();
    }

    private void check(Row r, UUID id, Own own, String about) throws Exception {
        String as = r.who() + ", " + about + " " + id;
        for (Object[] query : new Object[][] {{"show", "ALL", "size", 100}, {"show", "ALL", "size", 100, "q", "zebra"}}) {
            ResultActions list = fetch(r.person(), MINE, query);
            assertThat(status(list)).as(as).isEqualTo(own.list);
            if (own.list == 200) {
                List<String> ids = read(list, "$.items[*].id");
                assertThat(ids.contains(id.toString())).as("%s, in the list %s", as, List.of(query)).isEqualTo(own == Own.SEES);
                assertThat(content(list)).as(as).doesNotContain(NOTE);
            }
        }
        ResultActions one = fetch(r.person(), MINE + "/" + id);
        assertThat(status(one)).as(as).isEqualTo(own.one);
        assertThat(content(one).contains(COMMENT)).as("%s, the comment", as).isEqualTo(own == Own.SEES);
        assertThat(content(one)).as(as).doesNotContain(NOTE);

        ResultActions all = fetch(r.person(), ALL, "size", 100, "q", "zebra");
        ResultActions opened = fetch(r.person(), ALL + "/" + id);
        switch (r.handling()) {
            case EVERYTHING -> {
                assertThat(ComplaintVisibilityTableIT.<List<String>>read(all, "$.items[*].id")).as(as).contains(id.toString());
                assertThat(content(opened)).as(as).contains(COMMENT, NOTE);
            }
            case REFUSED -> assertThat(List.of(status(all), status(opened))).as(as).containsOnly(403);
            case NOT_FOUND -> {
                assertThat(ComplaintVisibilityTableIT.<List<String>>read(all, "$.items[*].id")).as(as).isEmpty();
                assertThat(status(opened)).as(as).isEqualTo(404);
            }
            case NOBODY -> assertThat(List.of(status(all), status(opened))).as(as).containsOnly(401);
        }
        for (Map.Entry<String, UUID> photo : photos.get(id).entrySet()) {
            boolean ofANote = photo.getKey().equals("note");
            assertThat(status(download(r.person(), MINE, id, photo.getValue()))).as("%s, the photo of the %s", as, photo.getKey()).isEqualTo(own == Own.SEES && ofANote ? 404 : own.one);
            assertThat(content(one).contains(photo.getValue().toString())).as("%s, the photo of the %s in the details", as, photo.getKey()).isEqualTo(own == Own.SEES && !ofANote);
            assertThat(status(download(r.person(), ALL, id, photo.getValue()))).as("%s, the photo of the %s for handlers", as, photo.getKey()).isEqualTo(switch (r.handling()) {
                case EVERYTHING -> 200;
                case REFUSED -> 403;
                case NOT_FOUND -> 404;
                case NOBODY -> 401;
            });
            assertThat(content(opened).contains(photo.getValue().toString())).as("%s, the photo of the %s in the view of handlers", as, photo.getKey()).isEqualTo(r.handling() == Handling.EVERYTHING);
        }
        if (r.handling() != Handling.EVERYTHING) {
            assertThat(content(all) + content(opened)).as(as).doesNotContain(NOTE, COMMENT, TITLE);
        }
        ResultActions item = fetch(r.person(), "/api/v1/me/inbox-items/" + (r.person() == null ? UUID.randomUUID() : inboxItem(r.person(), id)));
        if (r.handling() == Handling.NOBODY) {
            assertThat(status(item)).as(as).isEqualTo(401);
        } else {
            assertThat(ComplaintVisibilityTableIT.<Boolean>read(item, "$.source.available")).as("%s, Open of the Inbox", as).isEqualTo(own == Own.SEES || r.handling() == Handling.EVERYTHING);
        }
    }

    /** As if he had been told about it while he could see it. */
    private UUID inboxItem(LoggedIn who, UUID complaint) {
        UUID id = UUID.randomUUID();
        db.update("insert into inbox_item (id, society_id, created_at, created_by, updated_at, updated_by, recipient_member_id, type, category, source_kind, source_id, title, body)"
                + " values (?, ?, now(), 'test', now(), 'test', ?, 'COMPLAINT_STATUS_CHANGED', 'COMPLAINTS', 'COMPLAINT', ?, 'Complaint', 'Open the complaint to read it.')", id,
                who.society().getId(), who.member().getId(), complaint);
        return id;
    }

    private List<UUID> complaints(LoggedIn handler, LoggedIn raiser, UUID flat) throws Exception {
        List<UUID> out = new ArrayList<>();
        for (String status : STATUSES) {
            UUID id = complaint(raiser, flat, state(status));
            db.update("update complaint set title = ?, comment_count = 1, note_count = 1 where id = ?", TITLE, id);
            entry(raiser, id, "RAISED", "RAISER");
            UUID comment = entry(handler, id, "COMMENT", "HANDLER", "text", COMMENT);
            UUID note = entry(handler, id, "NOTE", "HANDLER", "text", NOTE);
            photos.put(id, Map.of("complaint", attachedPhoto(raiser, id, null, "ALL"), "comment", attachedPhoto(handler, id, comment, "ALL"), "note", attachedPhoto(handler, id, note, "HANDLERS")));
            out.add(id);
        }
        return out;
    }

    private void check(List<Row> table, List<UUID> flat, List<UUID> common) throws Exception {
        for (Row r : table) {
            for (UUID id : flat) {
                check(r, id, r.flat(), "flat");
            }
            for (UUID id : common) {
                check(r, id, r.common(), "common area");
            }
        }
    }

    private LoggedIn linked(LoggedIn of, String name, Role role, UUID flat, String relation) {
        LoggedIn p = person(of, name, role);
        link(p, flat, relation, null);
        return p;
    }

    /** A complaint of an owner; the owner, everybody around him, and the committee. */
    @Test
    void theTableForAComplaintOfAnOwner() throws Exception {
        LoggedIn admin = person(handler(), "Society Admin", Role.SOCIETY_ADMIN);
        UUID flat = flat(admin);
        LoggedIn raiser = linked(admin, "Raiser", Role.OWNER, flat, "OWNER");
        List<UUID> ofFlat = complaints(admin, raiser, flat);
        List<UUID> common = complaints(admin, raiser, null);

        LoggedIn withFlat = person(admin, "Committee member of the same flat", Role.COMMITTEE_MEMBER, Role.OWNER);
        link(withFlat, flat, "OWNER", null);
        LoggedIn treasurerWithFlat = person(admin, "Treasurer of the same flat", Role.TREASURER, Role.OWNER);
        link(treasurerWithFlat, flat, "OWNER", null);
        LoggedIn left = linked(admin, "Co-owner who left", Role.OWNER, flat, "OWNER");
        moveOut(left, flat);
        List<Row> table = List.of(
                new Row("Society Admin", admin, Own.REFUSED, Own.REFUSED, Handling.EVERYTHING),
                new Row("Committee member", person(admin, "Committee", Role.COMMITTEE_MEMBER), Own.REFUSED, Own.REFUSED, Handling.EVERYTHING),
                new Row("Committee member with a flat", withFlat, Own.LIST_WITHOUT_IT, Own.LIST_WITHOUT_IT, Handling.EVERYTHING),
                new Row("Treasurer", person(admin, "Treasurer", Role.TREASURER), Own.REFUSED, Own.REFUSED, Handling.REFUSED),
                new Row("Treasurer with a flat", treasurerWithFlat, Own.LIST_WITHOUT_IT, Own.LIST_WITHOUT_IT, Handling.REFUSED),
                new Row("Raiser, owner", raiser, Own.SEES, Own.SEES, Handling.REFUSED),
                new Row("Co-owner", linked(admin, "Co-owner", Role.OWNER, flat, "OWNER"), Own.LIST_WITHOUT_IT, Own.LIST_WITHOUT_IT, Handling.REFUSED),
                new Row("Tenant of the flat", linked(admin, "Tenant", Role.TENANT, flat, "TENANT"), Own.LIST_WITHOUT_IT, Own.LIST_WITHOUT_IT, Handling.REFUSED),
                new Row("Family member of the flat", linked(admin, "Family", Role.FAMILY_MEMBER, flat, "FAMILY"), Own.LIST_WITHOUT_IT, Own.LIST_WITHOUT_IT, Handling.REFUSED),
                new Row("Owner of another flat", owner(admin, "Neighbour"), Own.LIST_WITHOUT_IT, Own.LIST_WITHOUT_IT, Handling.REFUSED),
                new Row("Co-owner who left", left, Own.REFUSED, Own.REFUSED, Handling.REFUSED),
                new Row("Owner without a link", person(admin, "Not linked", Role.OWNER), Own.REFUSED, Own.REFUSED, Handling.REFUSED),
                new Row("Owner in another society", owner(handler(), "Stranger"), Own.LIST_WITHOUT_IT, Own.LIST_WITHOUT_IT, Handling.REFUSED),
                new Row("Handler of another society", handler(), Own.REFUSED, Own.REFUSED, Handling.NOT_FOUND),
                new Row("Nobody", null, Own.NOBODY, Own.NOBODY, Handling.NOBODY));
        check(table, ofFlat, common);
    }

    /** The raiser himself in every relation, and after everything that can happen to him. */
    @Test
    void theTableForTheRaiserHimself() throws Exception {
        LoggedIn admin = handler();
        String[][] relations = {{"OWNER", "OWNER"}, {"TENANT", "TENANT"}, {"FAMILY_MEMBER", "FAMILY"}};
        for (String[] r : relations) {
            UUID flat = flat(admin);
            LoggedIn owner = linked(admin, "The owner", Role.OWNER, flat, "OWNER");
            LoggedIn raiser = linked(admin, "Raiser", Role.valueOf(r[0]), flat, r[1]);
            List<UUID> ofFlat = complaints(admin, raiser, flat);
            List<UUID> common = complaints(admin, raiser, null);
            check(List.of(new Row("Raiser as " + r[1], raiser, Own.SEES, Own.SEES, Handling.REFUSED),
                    new Row("Owner when a " + r[1] + " raised it", owner, Own.LIST_WITHOUT_IT, Own.LIST_WITHOUT_IT, Handling.REFUSED)), ofFlat, common);

            UUID next = flat(admin);
            link(raiser, next, r[1], null);
            moveOut(raiser, flat);
            check(List.of(new Row(r[1] + " who lives in another flat now", raiser, Own.LIST_WITHOUT_IT, Own.SEES, Handling.REFUSED)), ofFlat, common);
            moveOut(raiser, next);
            check(List.of(new Row(r[1] + " without a flat", raiser, Own.REFUSED, Own.REFUSED, Handling.REFUSED)), ofFlat, common);
            db.update("update flat_link set moved_out_on = null, end_reason = null where member_id = ? and flat_id = ?", raiser.member().getId(), next);
            db.update("update society_member set status = 'DEACTIVATED' where id = ?", raiser.member().getId());
            check(List.of(new Row("Deactivated " + r[1], raiser, Own.NOBODY, Own.NOBODY, Handling.NOBODY)), ofFlat, common);
        }
    }

    /** AC-5.9: a handler who raised it himself is both, each at its own address; without the role he is the raiser only. */
    @Test
    void theTableForAHandlerWhoRaisedIt() throws Exception {
        LoggedIn admin = handler();
        UUID flat = flat(admin);
        LoggedIn both = person(admin, "Both", Role.COMMITTEE_MEMBER, Role.OWNER);
        link(both, flat, "OWNER", null);
        List<UUID> ofFlat = complaints(admin, both, flat);
        List<UUID> common = complaints(admin, both, null);
        check(List.of(new Row("Handler and raiser", both, Own.SEES, Own.SEES, Handling.EVERYTHING)), ofFlat, common);
        db.update("update society_member set roles = '{OWNER}' where id = ?", both.member().getId());
        check(List.of(new Row("Lost the role", both, Own.SEES, Own.SEES, Handling.REFUSED)), ofFlat, common);
        db.update("update society_member set roles = '{OWNER,COMMITTEE_MEMBER}' where id = ?", both.member().getId());
        link(both, flat(admin), "OWNER", null);
        moveOut(both, flat);
        check(List.of(new Row("Handler who left the flat", both, Own.LIST_WITHOUT_IT, Own.SEES, Handling.EVERYTHING)), ofFlat, common);
    }
}
