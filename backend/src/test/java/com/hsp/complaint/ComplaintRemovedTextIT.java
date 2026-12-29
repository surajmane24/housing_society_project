package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.ResultActions;

/**
 * B-075 (AC-B075.1 to .3): a text that was taken away is in no table of the database, in no message, no answer and no log line, and nothing that stays was made from
 * it. The request that brought it, sent again, does not bring it back; nor does the same request at the same moment.
 */
@ExtendWith(OutputCaptureExtension.class)
class ComplaintRemovedTextIT extends ComplaintMessageSupport {

    private static final String GONE = "Quaggazz";
    private static final String REASON = "It names a neighbour";

    /** Every text a person can write about a complaint. */
    enum Kind { TITLE, DESCRIPTION, PLACE, COMMENT, REPLY, NOTE, RESOLUTION_NOTE, REASON_NOT_SOLVED, REASON_REOPENED, REASON_WITHDRAWN, RATING_WITH_CONFIRMATION, RATING_ALONE, WORK_CHANGED, WORK_EMPTIED }

    /** @param again the request that brought the text, with its key */
    private record Sent(String id, UUID key, Callable<ResultActions> again, Callable<ResultActions> remove) {}

    LoggedIn handler;
    LoggedIn raiser;

    @BeforeEach
    void people() throws Exception {
        handler = committee(handler(), "Handler Joshi");
        raiser = residentWithPhone(handler, "Ramesh Kulkarni");
    }

    private ResultActions remove(Object complaint, String target, Object targetId) throws Exception {
        return step(handler, ALL, complaint, "removals", UUID.randomUUID(), with(Map.of(), "target", target, "targetId", targetId, "reason", REASON));
    }

    /** Writes the text on a new complaint. */
    private Sent write(Kind kind) throws Exception {
        UUID key = UUID.randomUUID();
        if (List.of(Kind.TITLE, Kind.DESCRIPTION, Kind.PLACE).contains(kind)) {
            Map<String, Object> form = form(null, kind.name().toLowerCase(java.util.Locale.ROOT), GONE + " and more");
            String id = read(raise(raiser, key, form).andExpect(status().isCreated()), "$.id");
            return new Sent(id, key, () -> raise(raiser, key, form), () -> remove(id, kind.name(), null));
        }
        String id = raised(raiser);
        if (List.of(Kind.REASON_NOT_SOLVED, Kind.REASON_REOPENED, Kind.RATING_WITH_CONFIRMATION, Kind.RATING_ALONE).contains(kind)) {
            done(handler, id, "resolve", "note", "Repaired");
        }
        if (kind == Kind.RATING_ALONE) {
            answered(raiser, id, "confirm");
        }
        Map<String, Object> his = Map.of("statusVersion", statusVersion(id));
        Map<String, Object> ours = Map.of("stateVersion", stateVersion(id));
        return switch (kind) {
            case COMMENT -> written(id, key, raiser, MINE, "comments", Map.of("text", GONE));
            case REPLY -> written(id, key, handler, ALL, "entries", Map.of("text", GONE, "kind", "REPLY"));
            case NOTE -> written(id, key, handler, ALL, "entries", Map.of("text", GONE));
            case RESOLUTION_NOTE -> written(id, key, handler, ALL, "resolve", with(ours, "note", GONE));
            case REASON_NOT_SOLVED -> written(id, key, raiser, MINE, "not-solved", with(his, "reason", GONE));
            case REASON_REOPENED -> written(id, key, handler, ALL, "reopen", with(ours, "reason", GONE));
            case REASON_WITHDRAWN -> written(id, key, raiser, MINE, "withdraw", with(his, "reason", GONE));
            case RATING_WITH_CONFIRMATION -> written(id, key, raiser, MINE, "confirm", with(his, "rating", Map.of("stars", 2, "text", GONE)));
            case RATING_ALONE -> written(id, key, raiser, MINE, "rating", Map.of("stars", 2, "text", GONE));
            // there is no removal of its own: the Committee writes something else, or nothing
            case WORK_CHANGED, WORK_EMPTIED -> new Sent(id, key, written(id, key, handler, ALL, "work-given-to", with(ours, "text", GONE)).again(),
                    () -> act(handler, id, "work-given-to", "text", kind == Kind.WORK_CHANGED ? "Vikas" : null));
            default -> throw new IllegalArgumentException(kind.name());
        };
    }

    private Sent written(String id, UUID key, LoggedIn who, String family, String step, Map<String, Object> body) throws Exception {
        Callable<ResultActions> request = () -> step(who, family, id, step, key, body);
        request.call().andExpect(status().is2xxSuccessful());
        Callable<ResultActions> remove = switch (step) {
            case "confirm", "rating" -> () -> remove(id, "RATING_TEXT", null);
            default -> {
                UUID entry = db.queryForObject("select id from complaint_entry where request_key = ?", UUID.class, key);
                yield () -> remove(id, "ENTRY_TEXT", entry);
            }
        };
        return new Sent(id, key, request, remove);
    }

    private List<String> hashes(UUID key) {
        return db.queryForList("select request_hash from complaint where request_key = ? union all select request_hash from complaint_entry where request_key = ?", String.class, key, key);
    }

    /** The tables with a row that holds this, in any column: the rows of this society and those of none. The other classes leave thousands of rows of other societies. */
    private List<String> tablesWith(String what) {
        return db.queryForList("select format('%I.%I', t.table_schema, t.table_name) as name, exists (select 1 from information_schema.columns c where c.table_schema = t.table_schema"
                + " and c.table_name = t.table_name and c.column_name = 'society_id') as scoped from information_schema.tables t where t.table_type = 'BASE TABLE'"
                + " and t.table_schema not in ('pg_catalog', 'information_schema') order by 1").stream().filter(t -> {
                    String mine = (boolean) t.get("scoped") ? "(t.society_id is null or t.society_id = '" + handler.society().getId() + "') and " : "";
                    return db.queryForObject("select exists (select 1 from " + t.get("name") + " t where " + mine + "t::text ilike ?)", Boolean.class, "%" + what + "%");
                }).map(t -> (String) t.get("name")).toList();
    }

    private String everyAnswer(String id) throws Exception {
        StringBuilder all = new StringBuilder();
        for (ResultActions a : List.of(fetch(raiser, MINE, "show", "ALL"), fetch(raiser, MINE + "/" + id), fetch(handler, ALL), fetch(handler, ALL + "/" + id), fetch(handler, ALL + "/figures"),
                fetch(raiser, INBOX), fetch(handler, INBOX))) {
            all.append(content(a.andExpect(status().isOk()))).append('\n');
        }
        return all.toString();
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void isNowhereAnyMore(Kind kind, CapturedOutput output) throws Exception {
        Sent sent = write(kind);
        String id = sent.id();
        assertThat(tablesWith(GONE)).as("the search of this test finds it").isNotEmpty().allMatch(t -> t.startsWith("public.complaint"));
        assertThat(everyAnswer(id)).contains(GONE);
        List<String> made = hashes(sent.key());
        assertThat(made).hasSize(1);
        // the messages about it are sent; those about what comes later are made after the removal
        process(handler);

        sent.remove().call().andExpect(status().isOk());
        process(handler);

        assertThat(tablesWith(GONE)).isEmpty();
        assertThat(tablesWith(made.getFirst())).as("nothing that was made from it").isEmpty();
        assertThat(hashes(sent.key())).hasSize(1).allMatch(h -> h.matches("[0-9a-f]{64}"));
        assertThat(everyAnswer(id)).doesNotContain(GONE);
        for (LoggedIn who : List.of(raiser, handler)) {
            assertThat(fetchTotal(who, who == raiser ? MINE : ALL)).as("the search").isZero();
            assertThat(pushes(who).toString()).doesNotContain(GONE);
        }

        // the lost answer of the first request: sent again, it changes nothing
        List<String> history = kinds(id);
        Map<String, Object> row = row(id);
        refused(sent.again().call(), 409, "COMPLAINT_ALREADY_SAVED");
        assertThat(kinds(id)).isEqualTo(history);
        assertThat(row(id)).isEqualTo(row);
        assertThat(tablesWith(GONE)).isEmpty();
        assertThat(output.getAll()).as("the log was watched").isNotBlank().doesNotContain(GONE).doesNotContain(made.getFirst());
    }

    private int fetchTotal(LoggedIn who, String list) throws Exception {
        return ComplaintRemovedTextIT.<Integer>read(fetch(who, list, "q", GONE), "$.totalItems");
    }

    /** One takes it away, one sends the first request again: whoever is first, the text is gone at the end. */
    @ParameterizedTest
    @EnumSource(Kind.class)
    void theSameRequestAtTheSameMoment(Kind kind) throws Exception {
        Sent sent = write(kind);
        String made = hashes(sent.key()).getFirst();
        Callable<Integer> remove = () -> sent.remove().call().andReturn().getResponse().getStatus();
        Callable<Integer> again = () -> sent.again().call().andReturn().getResponse().getStatus();
        List<Integer> answers = both(remove, again);
        assertThat(answers.get(0)).isEqualTo(200);
        assertThat(answers.get(1)).isIn(200, 201, 409);
        assertThat(tablesWith(GONE)).isEmpty();
        assertThat(tablesWith(made)).isEmpty();
        refused(sent.again().call(), 409, "COMPLAINT_ALREADY_SAVED");
    }

    /** One takes a text away while others change the complaint: no change writes the old text back. */
    @Test
    void aChangeAtTheSameMomentBringsNothingBack() throws Exception {
        LoggedIn second = committee(handler, "Handler Pawar");
        for (Kind kind : List.of(Kind.TITLE, Kind.DESCRIPTION, Kind.PLACE)) {
            Sent sent = write(kind);
            Map<String, Object> body = Map.of("stateVersion", 0, "category", "PARKING");
            List<Integer> answers = both(() -> sent.remove().call().andReturn().getResponse().getStatus(),
                    () -> step(second, ALL, sent.id(), "category", UUID.randomUUID(), body).andReturn().getResponse().getStatus());
            assertThat(answers).as(kind.name()).containsExactly(200, 200);
            assertThat(row(sent.id())).containsEntry("category", "PARKING");
            comment(raiser, sent.id(), "Thank you");
            assertThat(tablesWith(GONE)).as(kind.name()).isEmpty();
        }
    }

    /** Taking one text away leaves the others, and the protection against sending twice, as they were. */
    @Test
    void theOtherTextsKeepTheirs() throws Exception {
        Sent gone = write(Kind.COMMENT);
        UUID key = UUID.randomUUID();
        Map<String, Object> other = Map.of("text", "Still here");
        step(raiser, MINE, gone.id(), "comments", key, other).andExpect(status().isCreated());
        String made = hashes(key).getFirst();
        gone.remove().call().andExpect(status().isOk());
        assertThat(hashes(key)).containsExactly(made);
        List<String> history = kinds(gone.id());
        step(raiser, MINE, gone.id(), "comments", key, other).andExpect(status().is2xxSuccessful());
        assertThat(kinds(gone.id())).isEqualTo(history);
    }
}
