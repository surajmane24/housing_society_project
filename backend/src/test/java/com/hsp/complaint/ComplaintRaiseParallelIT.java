package com.hsp.complaint;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

/** AC-2.2, AC-2.6, AC-15.1 with requests at the same moment. */
class ComplaintRaiseParallelIT extends ComplaintApiSupport {

    private List<Integer> statuses(List<Callable<Integer>> calls) throws Exception {
        return together(calls);
    }

    private Callable<Integer> call(LoggedIn who, UUID key) {
        return () -> raise(who, key, form(null)).andReturn().getResponse().getStatus();
    }

    private void numbersWithoutAHole(LoggedIn of, int howMany) {
        assertThat(db.queryForList("select number from complaint where society_id = ? order by number", Long.class, of.society().getId()))
                .containsExactlyElementsOf(LongStream.rangeClosed(1, howMany).boxed().toList());
        assertThat(count("complaint_entry", of)).isEqualTo(howMany);
    }

    @Test
    void twentyOfOnePersonAreFive() throws Exception {
        LoggedIn me = owner(handler(), "Ramesh Kulkarni");
        List<Integer> found = statuses(Collections.nCopies(20, 0).stream().map(i -> call(me, UUID.randomUUID())).toList());
        assertThat(found).filteredOn(s -> s == 201).hasSize(5);
        assertThat(found).filteredOn(s -> s == 429).hasSize(15);
        numbersWithoutAHole(me, 5);
    }

    @Test
    void oneFormTenTimesIsOneComplaint() throws Exception {
        LoggedIn me = owner(handler(), "Ramesh Kulkarni");
        List<Integer> found = statuses(Collections.nCopies(10, call(me, UUID.randomUUID())));
        assertThat(found).filteredOn(s -> s == 201).hasSize(1);
        assertThat(found).filteredOn(s -> s == 200).hasSize(9);
        numbersWithoutAHole(me, 1);
    }

    /** Different people do not wait for each other's lock, only for the number. */
    @Test
    void manyPeopleGetDifferentNumbers() throws Exception {
        LoggedIn handler = handler();
        List<Callable<Integer>> calls = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            LoggedIn someone = owner(handler, "Resident " + i);
            calls.add(call(someone, UUID.randomUUID()));
            calls.add(call(someone, UUID.randomUUID()));
        }
        assertThat(statuses(calls)).containsOnly(201);
        numbersWithoutAHole(handler, 20);
    }
}
