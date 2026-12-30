package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.service.HmacHasher;
import com.hsp.auth.service.NetworkAddress;
import com.hsp.auth.service.OperatorPasses;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AuthApi.Device;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.jayway.jsonpath.JsonPath;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Gate G-2, ADR-006 point 6, written by the security tester: whatever happened to a person, a code request that is not known gets the answer it would get for a
 * number that nobody has. {@code StrangerNoticesNothingTesterIT} goes through logins and codes; this one through what other people and the operator do with the
 * person: another address, another number, an ended access, a pass that is given, given again, used or over. Each with the general codes free, almost used up and used up.
 */
class StrangerAfterAChangeSecurityTesterIT extends AccountTestBase {

    @Autowired HmacHasher hasher;
    @Autowired OperatorPasses passes;

    private LoggedIn admin;

    /** What happened to the person before the stranger asks. */
    private interface Event {
        void happen(LoggedIn person, String home, Device device) throws Exception;
    }

    @BeforeEach
    void society() {
        admin = login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private void byAdmin(MockHttpServletRequestBuilder request, LoggedIn person, String more) throws Exception {
        mvc.perform(request.header("Authorization", sameSession(admin).bearer()).contentType("application/json").content("{\"version\":" + version(person) + more + "}"))
                .andExpect(status().is2xxSuccessful());
    }

    private void open(LoggedIn person, String address) {
        SocietyContext.runAs(admin.society().getId(), () -> passes.open(person.person().getMobile(), NetworkAddress.parse(address).orElseThrow()));
    }

    private Map<String, Event> events() {
        String people = "/api/v1/people/";
        Map<String, Event> all = new LinkedHashMap<>();
        all.put("nothing", (p, home, device) -> { });
        all.put("a code from the reserve or a general one", (p, home, device) -> auth.requestCode(p.person().getMobile().e164(), home, device));
        all.put("another address by the admin", (p, home, device) -> adminSets(sameSession(admin), p, fresh("other")).andExpect(status().isOk()));
        all.put("another address by himself", (p, home, device) -> {
            String mine = fresh("mine");
            finish(sameSession(p), mine, upToTheNewCode(sameSession(p), mine)).andExpect(status().isOk());
        });
        all.put("another number", (p, home, device) -> byAdmin(put(people + p.member().getId() + "/mobile"), p, ",\"mobile\":\"" + TestLogin.randomMobile().e164() + "\""));
        all.put("access ended", (p, home, device) -> byAdmin(post(people + p.member().getId() + "/deactivate"), p, ""));
        all.put("access ended and given back", (p, home, device) -> {
            byAdmin(post(people + p.member().getId() + "/deactivate"), p, "");
            byAdmin(post(people + p.member().getId() + "/reactivate"), p, "");
        });
        all.put("a pass", (p, home, device) -> open(p, home));
        all.put("a pass, then one for another address", (p, home, device) -> {
            open(p, home);
            open(p, TestLogin.randomAddress());
        });
        all.put("a pass and a code by it", (p, home, device) -> {
            open(p, home);
            auth.requestCode(p.person().getMobile().e164(), home, Device.UNKNOWN);
        });
        all.put("a pass that is over", (p, home, device) -> {
            open(p, home);
            owner.update("update operator_pass set created_at = created_at - interval '1 hour', expires_at = expires_at - interval '1 hour' where person_id = ?", p.person().getId());
        });
        return all;
    }

    /** General codes of a number, all from different network addresses, the newest 10 minutes old. */
    private void general(MobileNumber number, int count) {
        for (int i = 0; i < count; i++) {
            Timestamp at = Timestamp.from(clock.instant().minus(Duration.ofMinutes(10L + i)));
            owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at, reserve)"
                    + " values (?, ?, ?, ?, false, 0, ?, ?::timestamptz + interval '10 minutes', false)", UUID.randomUUID(), hasher.mobileHash(number),
                    hasher.networkHash(TestLogin.randomAddress()), hasher.hash("x"), at, at);
        }
    }

    /** A general code of the owner is one that anybody could have asked for: the other number gets the same one. */
    private void mirror(MobileNumber from, MobileNumber to) {
        owner.update("delete from login_code where mobile_hash = ?", hasher.mobileHash(to));
        owner.update("insert into login_code (id, mobile_hash, address_hash, code_hash, deliverable, attempts, created_at, expires_at, reserve)"
                + " select gen_random_uuid(), ?, address_hash, code_hash, false, 0, created_at, expires_at, false from login_code where mobile_hash = ? and not reserve",
                hasher.mobileHash(to), hasher.mobileHash(from));
    }

    private record Answer(int status, long seconds, Map<String, String> headers, Set<String> fields) {}

    private Answer stranger(MobileNumber number) throws Exception {
        MockHttpServletResponse r = auth.requestCode(number.e164(), TestLogin.randomAddress(), Device.UNKNOWN).andReturn().getResponse();
        Map<String, Object> body = JsonPath.read(r.getContentAsString(), "$");
        Map<String, String> headers = new TreeMap<>();
        r.getHeaderNames().stream().filter(h -> !h.equals("Retry-After")).forEach(h -> headers.put(h, h.equals("X-Request-Id") ? "random for everybody" : String.join(",", r.getHeaders(h))));
        return new Answer(r.getStatus(), body.get("retryAfterSeconds") instanceof Number n ? n.longValue() : 0, headers, new java.util.TreeSet<>(body.keySet()));
    }

    @Test
    void whateverHappenedToThePersonAStrangerGetsTheSameAnswer() throws Exception {
        List<String> seen = new ArrayList<>();
        for (int before : List.of(0, 4, 5)) {
            for (Map.Entry<String, Event> event : events().entrySet()) {
                clean();
                String as = event.getKey() + ", " + before + " general codes";
                MobileNumber number = TestLogin.randomMobile();
                MobileNumber nobody = TestLogin.randomMobile();
                LoggedIn person = login.login(login.member(admin.society(), number, "Asha Test", Set.of(Role.OWNER), com.hsp.people.entity.MemberStatus.ACTIVE), "MOBILE");
                String home = TestLogin.randomAddress();
                auth.requestCode(number.e164(), home, Device.UNKNOWN).andExpect(status().isAccepted());
                String mark = JsonPath.read(auth.login(number, loginCodes.lastCode(number).orElseThrow(), "MOBILE").andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
                        "$.deviceMark");
                owner.update("delete from login_code where mobile_hash = ?", hasher.mobileHash(number));
                general(number, before);
                event.getValue().happen(person, home, Device.phone(mark));
                mirror(number, nobody);
                for (Duration later : List.of(Duration.ofSeconds(2), Duration.ofSeconds(31), Duration.ofMinutes(2), Duration.ofMinutes(47))) {
                    clock.advance(later);
                    Answer his = stranger(number);
                    Answer nobodys = stranger(nobody);
                    assertThat(his.status()).as(as).isEqualTo(nobodys.status());
                    assertThat(his.seconds()).as(as).isBetween(nobodys.seconds() - 3, nobodys.seconds() + 3);
                    assertThat(his.headers()).as(as).isEqualTo(nobodys.headers());
                    assertThat(his.fields()).as(as).isEqualTo(nobodys.fields());
                    seen.add(before + ":" + his.status());
                }
            }
        }
        assertThat(seen).as("accepted and refused, both").contains("0:202", "0:429", "5:429", "5:202");
    }
}
