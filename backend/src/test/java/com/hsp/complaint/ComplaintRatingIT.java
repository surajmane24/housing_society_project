package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Callable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** US-12: a rating after the closing; in the confirming step: {@code ComplaintRaiserStepsIT}. The average: {@code ComplaintFiguresIT}. */
class ComplaintRatingIT extends ComplaintApiSupport {

    LoggedIn handler;
    LoggedIn raiser;

    @BeforeEach
    void people() {
        handler = handler();
        raiser = owner(handler, "Ramesh Kulkarni");
    }

    private ResultActions rate(UUID id, Object... body) throws Exception {
        return step(raiser, MINE, id, "rating", UUID.randomUUID(), with(Map.of("stars", 4), body));
    }

    /** AC-12.1, 12.2, 12.5: once, for good, seen by him and by the handlers. The numbers of the steps stay (D-8). */
    @Test
    void once() throws Exception {
        for (String how : new String[] {"CONFIRMED", "AUTO"}) {
            UUID id = complaint(raiser, null, state("CLOSED"));
            db.update("update complaint set closed_how = ? where id = ?", how, id);
            Map<String, Object> rating = read(rate(id, "text", " =1+1 <b>good</b> ").andExpect(status().isOk()), "$.rating");
            assertThat(rating).containsEntry("stars", 4).containsEntry("text", "=1+1 <b>good</b>");
            assertThat(stateVersion(id)).isZero();
            assertThat(kinds(id)).containsExactly("RATED");
            assertThat(at(row(id).get("last_public_at"))).isEqualTo(at(row(id).get("rated_at")));
            refused(rate(id, "stars", 1), 409, "COMPLAINT_ALREADY_RATED");
            assertThat(ComplaintRatingIT.<Map<String, Object>>read(fetch(handler, ALL + "/" + id), "$.rating")).isEqualTo(rating);
            assertThat(row(id)).containsEntry("rating_stars", 4);
        }
    }

    @Test
    void ofTwoAtTheSameMomentOneIsSaved() throws Exception {
        for (int i = 0; i < 5; i++) {
            UUID id = complaint(raiser, null, state("CLOSED"));
            Callable<Integer> call = () -> rate(id).andReturn().getResponse().getStatus();
            assertThat(both(call, call)).containsExactlyInAnyOrder(200, 409);
            assertThat(kinds(id)).containsExactly("RATED");
        }
    }

    /** AC-12.3, Q29: 30 times 24 hours, with the clock. */
    @Test
    void thirtyDays() throws Exception {
        UUID last = complaint(raiser, null, state("CLOSED"));
        UUID late = complaint(raiser, null, state("CLOSED"));
        db.update("update complaint set closed_at = ? where society_id = ?", Timestamp.from(now()), raiser.society().getId());
        clock.advance(Duration.ofDays(30).minusMinutes(1));
        raiser = again(raiser);
        assertThat(ComplaintRatingIT.<Boolean>read(fetch(raiser, MINE + "/" + last), "$.actions.rate")).isTrue();
        rate(last).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(1));
        assertThat(ComplaintRatingIT.<Boolean>read(fetch(raiser, MINE + "/" + late), "$.actions.rate")).isFalse();
        refused(rate(late), 409, "COMPLAINT_RATING_NOT_POSSIBLE");
        assertThat(kinds(late)).isEmpty();
    }

    @Test
    void whatCannotBeRated() throws Exception {
        for (String status : new String[] {"OPEN", "IN_PROGRESS", "RESOLVED"}) {
            refused(rate(complaint(raiser, null, state(status))), 409, "COMPLAINT_RATING_NOT_POSSIBLE");
        }
        UUID withdrawn = complaint(raiser, null, "status", "CLOSED", "closed_how", "WITHDRAWN", "closed_at", now());
        refused(rate(withdrawn), 409, "COMPLAINT_RATING_NOT_POSSIBLE");
    }

    @Test
    void starsAndText() throws Exception {
        UUID id = complaint(raiser, null, state("CLOSED"));
        for (Object stars : new Object[] {null, 0, 6, -1}) {
            invalid(rate(id, "stars", stars), "stars");
        }
        invalid(rate(id, "stars", 9, "text", "bell\u0007"), "stars", "text");
        invalid(rate(id, "text", "x".repeat(501)), "text");
        for (String stars : new String[] {"4.5", "\"4.5\"", "1e999", "\"many\"", "99999999999"}) {
            send(raiser, post(MINE + "/" + id + "/rating").header("Idempotency-Key", UUID.randomUUID()).contentType(MediaType.APPLICATION_JSON).content("{\"stars\":" + stars + "}"))
                    .andExpect(status().isBadRequest());
        }
        assertThat(row(id)).containsEntry("rating_stars", null);
        rate(id, "text", "  ").andExpect(status().isOk());
        assertThat(row(id)).containsEntry("rating_text", null);
    }
}
