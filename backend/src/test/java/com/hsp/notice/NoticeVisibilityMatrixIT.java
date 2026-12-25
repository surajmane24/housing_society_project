package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.http.HttpStatus;
import org.springframework.test.web.servlet.ResultActions;

/**
 * F-008 AC-10.11 (design 10.3): every kind of person against every state of a notice, through every door: the feed, its search, the details, the mark
 * "New", "Open" of the Inbox and every file.
 */
class NoticeVisibilityMatrixIT extends NoticeApiSupport {

    /** What a kind of person gets. */
    private enum Rule {
        /** Every state by its id; the feed has live notices only (AC-8.3). */
        MANAGER,
        /** Live notices; 404 for the rest. */
        READER,
        /** 403 {@code NOTICES_NOT_LINKED} at every address. */
        NOT_LINKED,
        /** 401 at every address: the login has ended. */
        NO_LOGIN,
        /** A reader or manager of another society: 404 for the notice, the own feed is empty. */
        OTHER_SOCIETY
    }

    private enum Person {
        SOCIETY_ADMIN(Rule.MANAGER),
        COMMITTEE_MEMBER(Rule.MANAGER),
        TREASURER(Rule.READER),
        OWNER(Rule.READER),
        TENANT(Rule.READER),
        FAMILY_MEMBER(Rule.READER),
        OWNER_WHO_LEFT_ONE_OF_TWO_FLATS(Rule.READER),
        MANAGER_WHO_LOST_THE_ROLE_AND_HAS_A_FLAT(Rule.READER),
        MANAGER_WHO_LOST_THE_ROLE_WITHOUT_A_FLAT(Rule.NOT_LINKED),
        MOVED_OUT_LOGIN_STILL_THERE(Rule.NOT_LINKED),
        NOT_LINKED_YET(Rule.NOT_LINKED),
        MOVED_OUT(Rule.NO_LOGIN),
        DEACTIVATED(Rule.NO_LOGIN),
        NOT_LOGGED_IN(Rule.NO_LOGIN),
        MANAGER_OF_ANOTHER_SOCIETY(Rule.OTHER_SOCIETY),
        OWNER_IN_ANOTHER_SOCIETY(Rule.OTHER_SOCIETY);

        private final Rule rule;

        Person(Rule rule) {
            this.rule = rule;
        }
    }

    private enum State {
        DRAFT,
        PUBLISHED,
        EXPIRED,
        WITHDRAWN
    }

    static Stream<Arguments> cells() {
        return Arrays.stream(Person.values()).flatMap(p -> Arrays.stream(State.values()).map(s -> Arguments.of(p, s)));
    }

    /** The person as they were when the notice was published; what happens to them comes in {@link #then}. */
    private LoggedIn before(Person p, LoggedIn a) {
        return switch (p) {
            case SOCIETY_ADMIN -> person(a, "Asha Rao", Role.SOCIETY_ADMIN);
            case COMMITTEE_MEMBER, MANAGER_WHO_LOST_THE_ROLE_WITHOUT_A_FLAT -> person(a, "Asha Rao", Role.COMMITTEE_MEMBER, Role.OWNER);
            case TREASURER -> person(a, "Asha Rao", Role.TREASURER);
            case MANAGER_WHO_LOST_THE_ROLE_AND_HAS_A_FLAT -> linked(person(a, "Asha Rao", Role.COMMITTEE_MEMBER, Role.OWNER), "OWNER");
            case OWNER, MOVED_OUT_LOGIN_STILL_THERE, MOVED_OUT, DEACTIVATED -> owner(a, "Asha Rao");
            case TENANT -> linked(person(a, "Asha Rao", Role.TENANT), "TENANT");
            case FAMILY_MEMBER -> linked(person(a, "Asha Rao", Role.FAMILY_MEMBER), "FAMILY");
            case OWNER_WHO_LEFT_ONE_OF_TWO_FLATS -> linked(owner(a, "Asha Rao"), "OWNER");
            case NOT_LINKED_YET -> person(a, "Asha Rao", Role.OWNER);
            case NOT_LOGGED_IN -> null;
            case MANAGER_OF_ANOTHER_SOCIETY -> manager();
            case OWNER_IN_ANOTHER_SOCIETY -> owner(manager(), "Asha Rao");
        };
    }

    private LoggedIn linked(LoggedIn who, String relation) {
        link(who, flat(who), relation, null);
        return who;
    }

    /** With the same login as before: every rule holds from the next request. */
    private void then(Person p, LoggedIn who) {
        switch (p) {
            case MANAGER_WHO_LOST_THE_ROLE_AND_HAS_A_FLAT, MANAGER_WHO_LOST_THE_ROLE_WITHOUT_A_FLAT ->
                db.update("update society_member set roles = array_remove(roles, 'COMMITTEE_MEMBER') where id = ?", who.member().getId());
            case OWNER_WHO_LEFT_ONE_OF_TWO_FLATS, MOVED_OUT_LOGIN_STILL_THERE -> moveOut(who, oneFlat(who));
            case MOVED_OUT -> {
                moveOut(who, oneFlat(who));
                db.update("update society_member set status = 'DEACTIVATED' where id = ?", who.member().getId());
            }
            case DEACTIVATED -> db.update("update society_member set status = 'DEACTIVATED' where id = ?", who.member().getId());
            default -> { }
        }
    }

    private UUID oneFlat(LoggedIn who) {
        return db.queryForObject("select flat_id from flat_link where member_id = ? order by id limit 1", UUID.class, who.member().getId());
    }

    /** An Inbox item about the notice, as if the person had been a reader when it was published. */
    private String inboxItem(LoggedIn who, String notice) {
        UUID id = UUID.randomUUID();
        db.update("insert into inbox_item (id, society_id, created_at, created_by, updated_at, updated_by, recipient_member_id, type, category, source_kind, source_id, title, body)"
                + " values (?, ?, now(), 'test', now(), 'test', ?, 'NOTICE_PUBLISHED', 'NOTICES', 'NOTICE', ?::uuid, 'New notice', 'Open it to read it.')", id, who.society().getId(),
                who.member().getId(), notice);
        return id.toString();
    }

    @ParameterizedTest(name = "{0}, {1}")
    @MethodSource("cells")
    void everyDoorGivesTheSameAnswer(Person p, State state) throws Exception {
        LoggedIn a = manager();
        String title = "Notice Zeta";
        List<String> files = List.of(picture(a), pdf(a));
        String id = switch (state) {
            case DRAFT -> draft(a, "title", title, "fileIds", files);
            case PUBLISHED, WITHDRAWN -> published(a, "title", title, "fileIds", files);
            case EXPIRED -> published(a, "title", title, "fileIds", files, "showUntil", today().toString());
        };
        LoggedIn who = before(p, a);
        if (state == State.WITHDRAWN) {
            withdraw(a, id, 0, "Wrong date").andExpect(r -> assertThat(r.getResponse().getStatus()).isEqualTo(200));
        } else if (state == State.EXPIRED) {
            clock.advance(Duration.ofDays(1));
            who = who == null ? null : again(who);
        }
        String item = who == null ? UUID.randomUUID().toString() : inboxItem(who, id);
        then(p, who);

        boolean live = state == State.PUBLISHED;
        boolean details = p.rule == Rule.MANAGER || p.rule == Rule.READER && live;
        boolean feed = (p.rule == Rule.MANAGER || p.rule == Rule.READER) && live;
        int feedStatus = switch (p.rule) {
            case NO_LOGIN -> 401;
            case NOT_LINKED -> 403;
            default -> 200;
        };
        int detailsStatus = details ? 200 : feedStatus == 200 ? 404 : feedStatus;

        inFeed(who, id, feedStatus, feed, true);
        inFeed(who, id, feedStatus, feed, true, "q", "zeta");
        inFeed(who, id, feedStatus, feed, true, "unreadOnly", "true");
        ResultActions inbox = fetch(who, "/api/v1/me/inbox-items/" + item);
        if (p.rule == Rule.NO_LOGIN) {
            answer(inbox, 401);
        } else {
            answer(inbox, 200);
            assertThat(NoticeApiSupport.<Boolean>read(inbox, "$.source.available")).as("Open").isEqualTo(details);
        }
        for (String file : files) {
            ResultActions got = answer(download(who, id, file), detailsStatus);
            if (detailsStatus == 403) {
                refused(got, 403, "NOTICES_NOT_LINKED");
            } else if (detailsStatus == 404) {
                // the words of an unknown notice: nothing says that there is a file
                refused(got, 404, "NOT_FOUND");
            }
        }
        assertThat(receipts(id)).as("a file is not a reading").isEmpty();
        ResultActions opened = answer(open(who, id), detailsStatus);
        String body = opened.andReturn().getResponse().getContentAsString();
        assertThat(body.contains(title)).as("details").isEqualTo(details);
        assertThat(body.contains("\"manage\":{")).as("the manager part").isEqualTo(p.rule == Rule.MANAGER);
        if (detailsStatus == 403) {
            refused(opened, 403, "NOTICES_NOT_LINKED");
        }
        assertThat(receipts(id)).as("a read receipt exactly for who saw a live notice").hasSize(details && live ? 1 : 0);
        inFeed(who, id, feedStatus, feed, false);
        if (feedStatus == 200) {
            inFeed(who, id, 200, false, false, "unreadOnly", "true");
        }
    }

    private void inFeed(LoggedIn who, String id, int status, boolean there, boolean isNew, String... query) throws Exception {
        ResultActions feed = answer(fetch(who, API, query), status);
        if (status == 200) {
            assertThat(NoticeApiSupport.<List<String>>read(feed, "$.items[*].id")).as("feed %s", List.of(query)).isEqualTo(there ? List.of(id) : List.of());
            assertThat(NoticeApiSupport.<Integer>read(feed, "$.totalItems")).isEqualTo(there ? 1 : 0);
            assertThat(NoticeApiSupport.<List<Boolean>>read(feed, "$.items[*].isNew")).as("New").isEqualTo(there ? List.of(isNew) : List.of());
        } else if (status == 403) {
            refused(feed, 403, "NOTICES_NOT_LINKED");
        }
    }

    private static ResultActions answer(ResultActions r, int status) {
        assertThat(HttpStatus.valueOf(r.andReturn().getResponse().getStatus())).as(r.andReturn().getRequest().getRequestURI()).isEqualTo(HttpStatus.valueOf(status));
        return r;
    }
}
