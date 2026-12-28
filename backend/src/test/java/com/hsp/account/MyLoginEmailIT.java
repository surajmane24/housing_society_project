package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.account.service.LoginEmailChangeService;
import com.hsp.common.error.HspException;
import com.hsp.common.security.Role;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.MediaType;

/** F-025 US-8, design 7.2 "takeover by changing the own address" and "two changes": whoever holds a session but not the mailbox gets nowhere. */
@ExtendWith(OutputCaptureExtension.class)
class MyLoginEmailIT extends AccountTestBase {

    @Autowired LoginEmailChangeService service;

    private LoggedIn owner() {
        return login.active(Set.of(Role.OWNER));
    }

    /** AC-8.2, 8.3, 8.5, 8.6, 14.6: the whole way, and everything that follows. */
    @Test
    void afterBothCodesTheNewAddressIsTheConfirmedLoginAddress(CapturedOutput output) throws Exception {
        LoggedIn me = owner();
        owner.update("update person set email_confirmed_at = now() where id = ?", me.person().getId()); // so the mail names him (B-097)
        LoggedIn phone = anotherSession(me, "MOBILE");
        String old = addressOf(me);
        String address = fresh("New.Asha");
        state(me).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("NONE")).andExpect(jsonPath("$.hasAddress").value(true))
                .andExpect(jsonPath("$.currentCodeValidUntil").doesNotExist());
        auth.requestCode(me.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        String loginCode = loginCodes.lastCodeTo(old).orElseThrow();
        String loginRequest = auth.lastRequestId(me.person().getMobile());

        start(me).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("PROVE_CURRENT")).andExpect(jsonPath("$.currentCodeValidUntil").exists());
        assertThat(email.calls()).as("one mail, to the current address").hasSize(1);
        String first = codeTo(old, CURRENT);
        assertThat(mailsTo(old, CURRENT).getFirst().body()).contains(me.person().getName()).contains(me.society().getName());
        prove(me, first).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("ENTER_NEW")).andExpect(jsonPath("$.proofValidUntil").exists());
        enter(me, address).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("PROVE_NEW"));
        assertThat(storedAddress(me)).as("nothing changed yet").isEqualTo(old);
        String second = codeTo(address, NEW);
        finish(me, address, second).andExpect(status().isOk()).andExpect(jsonPath("$.email").value(address)).andExpect(jsonPath("$.emailConfirmed").value(true));

        assertThat(storedAddress(me)).isEqualTo(address);
        assertThat(confirmed(me)).isTrue();
        // (a) and (b): each mailbox is told, and no mail shows the other address
        assertThat(mailsTo(old, "LOGIN_EMAIL_CHANGED_OLD")).singleElement().satisfies(m -> assertThat(m.body())
                .contains("The login e-mail address of your HSP account at " + me.society().getName() + " was changed on ")
                .contains(". If this was not you, contact your committee at once.").doesNotContain("by your Society Admin").doesNotContainIgnoringCase(address));
        assertThat(mailsTo(address, "LOGIN_EMAIL_CHANGED_NEW")).singleElement().satisfies(m -> assertThat(m.body()).doesNotContain(old));
        nts.process(me.society().getId());
        assertThat(nts.inboxOf(me.member().getId())).extracting(i -> i.get("type")).containsExactly("LOGIN_EMAIL_CHANGED");
        // the other session ends, this one stays, and the open login code is dead
        me(phone).andExpect(status().isUnauthorized());
        me(me).andExpect(status().isOk());
        assertThat(owner.queryForObject("select end_reason from login_session where id = ?", String.class, phone.sessionId())).isEqualTo("EMAIL_CHANGED");
        refused(auth.loginWithId(loginRequest, me.person().getMobile(), loginCode, "WEB", TestLogin.randomAddress()), 400, "OTP_NOT_VALID");
        // the next code goes to the new address
        clock.advance(Duration.ofMinutes(2));
        auth.requestCode(me.person().getMobile(), TestLogin.randomAddress()).andExpect(status().isAccepted());
        assertThat(loginCodes.mailsTo(old)).hasSize(1);
        auth.login(me.person().getMobile(), loginCodes.lastCodeTo(address).orElseThrow(), "WEB").andExpect(status().isOk());

        Map<String, Object> audit = audits(me, "EMAIL_CHANGED").getFirst();
        assertThat(audit).containsEntry("actor", me.person().getId().toString()).containsEntry("path", "SELF").containsEntry("confirmed", "true");
        assertThat((String) audit.get("old")).matches("[0-9a-f]{64}").isNotEqualTo(audit.get("new"));
        assertThat(audits(me, "EMAIL_CONFIRMED")).filteredOn(a -> "change".equals(a.get("path"))).hasSize(1);
        assertThat(output.getAll()).doesNotContain(first).doesNotContain(second).doesNotContain(address).doesNotContain(old);
        assertThat(owner.queryForList("select t::text from email_confirmation t where member_id = ?", String.class, me.member().getId())).hasSize(2)
                .noneMatch(r -> r.contains(first) || r.contains(second) || r.contains(address) || r.contains(old));
    }

    /** AC-8.2, 8.8: no step can be skipped, and nothing is mailed for a skipped one. */
    @Test
    void noStepCanBeSkipped() throws Exception {
        LoggedIn me = owner();
        String address = fresh("thief");
        refused(enter(me, address), 409, "EMAIL_CHANGE_NOT_PROVED");
        refused(finish(me, address, "123456"), 409, "EMAIL_CHANGE_NOT_PROVED");
        refused(prove(me, "123456"), 400, "EMAIL_CODE_NOT_VALID");
        assertThat(email.calls()).isEmpty();
        start(me).andExpect(status().isOk());
        String code = codeTo(addressOf(me), CURRENT);
        refused(enter(me, address), 409, "EMAIL_CHANGE_NOT_PROVED");
        // the code of step one is not the code of the new mailbox
        refused(finish(me, address, code), 409, "EMAIL_CHANGE_NOT_PROVED");
        prove(me, code).andExpect(status().isOk());
        refused(finish(me, address, code), 400, "EMAIL_CODE_NOT_VALID");
        // the code was for another address than the one that is sent with it
        enter(me, address).andExpect(status().isOk());
        refused(finish(me, fresh("other"), codeTo(address, NEW)), 400, "EMAIL_CODE_NOT_VALID");
        assertThat(storedAddress(me)).isEqualTo(addressOf(me));
        assertThat(mailsTo(address, NEW)).hasSize(1);
    }

    /** AC-8.1, 8.11: saving the profile cannot change or remove the address. */
    @Test
    void savingTheProfileDoesNotTouchTheAddress() throws Exception {
        LoggedIn me = owner();
        for (String sent : new String[] {"\"" + fresh("thief") + "\"", "\"\"", "null"}) {
            mvc.perform(put("/api/v1/me").header("Authorization", me.bearer()).contentType(MediaType.APPLICATION_JSON)
                    .content("{\"name\":\"Asha Patil\",\"email\":" + sent + ",\"language\":\"en\",\"version\":" + version(me) + "}")).andExpect(status().isOk())
                    .andExpect(jsonPath("$.email").value(addressOf(me)));
        }
        assertThat(storedAddress(me)).isEqualTo(addressOf(me));
        upToTheNewAddress(me);
        for (String bad : new String[] {"", "   ", "no-address", "a@b", "x@example.in,y@example.in", "x@example.in\\r\\nBcc: y@example.in", "a\\u202Eb@example.in", "a\\u200Bb@example.in"}) {
            enter(me, bad).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        }
        send(me, "/new-address", "{}").andExpect(status().isBadRequest());
        assertThat(email.calls()).as("only the code to the current address").hasSize(1);
    }

    /** AC-8.7: the proof belongs to the session that made it. */
    @Test
    void aProofIsWorthNothingInAnotherSession() throws Exception {
        LoggedIn me = owner();
        LoggedIn other = anotherSession(me, "WEB");
        String address = fresh("new");
        start(me).andExpect(status().isOk());
        refused(prove(other, codeTo(addressOf(me), CURRENT)), 400, "EMAIL_CODE_NOT_VALID");
        prove(me, codeTo(addressOf(me), CURRENT)).andExpect(status().isOk());
        state(other).andExpect(jsonPath("$.step").value("NONE"));
        refused(enter(other, address), 409, "EMAIL_CHANGE_NOT_PROVED");
        enter(me, address).andExpect(status().isOk());
        refused(finish(other, address, codeTo(address, NEW)), 409, "EMAIL_CHANGE_NOT_PROVED");
        finish(me, address, codeTo(address, NEW)).andExpect(status().isOk());
    }

    /**
     * AC-8.2, 8.3, 8.4, 8.7: each code ends after 15 minutes, and a new address can be named for 15 minutes; the old address stays. Until B-092 the last step
     * was refused after 15 minutes, too, although the code was still valid; AC-8.7 was corrected on 2026-12-28.
     */
    @Test
    void everythingEndsAfterFifteenMinutes() throws Exception {
        LoggedIn me = owner();
        String address = fresh("new");
        start(me).andExpect(status().isOk());
        String code = codeTo(addressOf(me), CURRENT);
        clock.advance(Duration.ofMinutes(15).plusSeconds(1));
        LoggedIn later = sameSession(me);
        refused(prove(later, code), 400, "EMAIL_CODE_NOT_VALID");
        state(later).andExpect(jsonPath("$.step").value("NONE"));

        upToTheNewAddress(later);
        clock.advance(Duration.ofMinutes(10));
        LoggedIn stillProved = sameSession(me);
        enter(stillProved, address).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(5).plusSeconds(1));
        LoggedIn late = sameSession(me);
        // the proof of the old mailbox is too old for another address; the code that was asked for with it still counts
        refused(enter(late, fresh("another")), 409, "EMAIL_CHANGE_NOT_PROVED");
        state(late).andExpect(jsonPath("$.step").value("PROVE_NEW"));
        clock.advance(Duration.ofMinutes(10));
        LoggedIn tooLate = sameSession(me);
        state(tooLate).andExpect(jsonPath("$.step").value("NONE"));
        refused(finish(tooLate, address, codeTo(address, NEW)), 409, "EMAIL_CHANGE_NOT_PROVED");
        refused(enter(tooLate, address), 409, "EMAIL_CHANGE_NOT_PROVED");
        assertThat(storedAddress(me)).isEqualTo(addressOf(me));
        assertThat(audits(me, "EMAIL_CHANGED")).isEmpty();
    }

    /** AC-B092.1, .2: a code asked for at minute 14 is accepted at minute 28; every time that is named is 15 minutes from the code. */
    @Test
    void aCodeThatIsStillValidIsNeverTooLate() throws Exception {
        LoggedIn me = owner();
        String old = addressOf(me);
        String address = fresh("new");
        start(me).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(14)); // the code of step 1 is used at its last minute: the whole change now takes 42 minutes
        LoggedIn proving = sameSession(me);
        prove(proving, codeTo(old, CURRENT)).andExpect(status().isOk());
        clock.advance(Duration.ofMinutes(14));
        LoggedIn entering = sameSession(me);
        java.time.Instant asked = clock.instant();
        enter(entering, address).andExpect(status().isOk());
        java.time.Instant until = java.time.Instant.parse(com.jayway.jsonpath.JsonPath.read(state(entering).andReturn().getResponse().getContentAsString(), "$.newCodeValidUntil"));
        assertThat(until).as("the screen").isBetween(asked.plus(Duration.ofMinutes(15)), clock.instant().plus(Duration.ofMinutes(15)));
        assertThat(mailsTo(address, NEW).getLast().body()).as("the mail").contains("15 minutes");
        clock.advance(Duration.ofMinutes(14));
        LoggedIn finishing = sameSession(me);
        state(finishing).andExpect(jsonPath("$.step").value("PROVE_NEW"));
        finish(finishing, address, wrongOf(codeTo(address, NEW))).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_WRONG"));
        finish(finishing, address, codeTo(address, NEW)).andExpect(status().isOk());
        assertThat(storedAddress(me)).isEqualTo(address);
    }

    /** B-092: the longer life of the proof helps neither another session nor a change that was cancelled or begun again. */
    @Test
    void anOldProofCountsOnlyForItsOwnChange() throws Exception {
        LoggedIn me = owner();
        String address = fresh("new");
        String code = upToTheNewCode(me, address);
        clock.advance(Duration.ofMinutes(10));
        LoggedIn same = sameSession(me);
        LoggedIn other = anotherSession(me, "MOBILE");
        refused(finish(other, address, code), 409, "EMAIL_CHANGE_NOT_PROVED");
        cancel(same).andExpect(status().isNoContent());
        refused(finish(same, address, code), 409, "EMAIL_CHANGE_NOT_PROVED");
        assertThat(storedAddress(me)).isEqualTo(addressOf(me));
    }

    /** AC-8.2, 8.3: five tries for each of the two codes; then also the right code is dead. */
    @Test
    void fiveWrongTriesKillEachCode() throws Exception {
        LoggedIn me = owner();
        String address = fresh("new");
        start(me).andExpect(status().isOk());
        String code = codeTo(addressOf(me), CURRENT);
        for (int i = 4; i >= 0; i--) {
            prove(me, wrongOf(code)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_WRONG")).andExpect(jsonPath("$.triesLeft").value(i));
        }
        refused(prove(me, code), 400, "EMAIL_CODE_NOT_VALID");
        clock.advance(Duration.ofSeconds(1));
        String newCode = upToTheNewCode(me, address);
        for (int i = 4; i >= 0; i--) {
            finish(me, address, wrongOf(newCode)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMAIL_CODE_WRONG")).andExpect(jsonPath("$.triesLeft").value(i));
        }
        refused(finish(me, address, newCode), 400, "EMAIL_CODE_NOT_VALID");
        assertThat(storedAddress(me)).isEqualTo(addressOf(me));
        for (String bad : new String[] {"12345", "1234567", "12345a", "१२३४५६", ""}) {
            prove(me, bad).andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors[0].field").value("code"));
        }
    }

    /** AC-8.9: three starts in 24 hours; the fourth says when again, and one audit row says that the limit was reached. */
    @Test
    void threeStartsInADay() throws Exception {
        LoggedIn me = owner();
        for (int i = 0; i < 3; i++) {
            start(sameSession(me)).andExpect(status().isOk());
            clock.advance(Duration.ofMinutes(61));
        }
        for (int i = 0; i < 3; i++) {
            start(sameSession(me)).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.limit").value("EMAIL_CHANGE"))
                    .andExpect(jsonPath("$.retryAfterSeconds").value(org.hamcrest.Matchers.allOf(org.hamcrest.Matchers.greaterThan(75_000), org.hamcrest.Matchers.lessThan(75_500))))
                    .andExpect(header().exists("Retry-After"));
        }
        assertThat(mailsTo(addressOf(me), CURRENT)).hasSize(3);
        assertThat(audits(me, "EMAIL_CHANGE_LIMIT_REACHED")).hasSize(1);
        // another session of the same person is the same person; somebody else is not limited
        refused(start(anotherSession(me, "MOBILE")), 429, "RATE_LIMITED");
        start(owner()).andExpect(status().isOk());
        clock.advance(Duration.ofHours(21));
        start(sameSession(me)).andExpect(status().isOk());
    }

    /** AC-8.9, 2.5: the mail limits hold for the codes to the new address too. */
    @Test
    void threeCodesAnHourToNewAddresses() throws Exception {
        LoggedIn me = owner();
        upToTheNewAddress(me);
        for (int i = 0; i < 3; i++) {
            enter(me, fresh("try" + i)).andExpect(status().isOk());
            clock.advance(Duration.ofSeconds(1));
        }
        enter(me, fresh("try4")).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("RATE_LIMITED")).andExpect(jsonPath("$.retryAfterSeconds").isNumber());
    }

    /** AC-8.10, 11.7: the same address is "nothing to change"; a rule of sharing is told only to somebody who has proved the mailbox. */
    @Test
    void theSharingRulesAreToldOnlyAfterTheProof() throws Exception {
        LoggedIn me = owner();
        LoggedIn treasurer = login.active(me.society(), Set.of(Role.TREASURER));
        upToTheNewAddress(me);
        refused(enter(me, addressOf(me).toUpperCase()), 409, "EMAIL_UNCHANGED");
        String taken = addressOf(treasurer);
        assertThat(mailsTo(addressOf(me), NEW)).isEmpty();
        enter(me, taken).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("PROVE_NEW"));
        finish(me, taken, wrongOf(codeTo(taken, NEW))).andExpect(jsonPath("$.code").value("EMAIL_CODE_WRONG"));
        finish(me, taken, codeTo(taken, NEW)).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("EMAIL_COMMITTEE_SHARED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("email"));
        assertThat(storedAddress(me)).isEqualTo(addressOf(me));
        assertThat(audits(me, "EMAIL_CHANGE_REFUSED")).singleElement().satisfies(a -> assertThat(a).containsEntry("path", "SELF").containsEntry("reason", "EMAIL_COMMITTEE_SHARED"));
        assertThat(audits(me, "EMAIL_CHANGE_REFUSED").getFirst().get("text").toString()).doesNotContain("@");
        // four people have it already
        String family = fresh("family");
        for (int i = 0; i < 4; i++) {
            owner.update("update person set email = ? where id = ?", family, login.active(me.society(), Set.of(Role.TENANT)).person().getId());
        }
        clock.advance(Duration.ofSeconds(1));
        enter(me, family).andExpect(status().isOk());
        refused(finish(me, family, codeTo(family, NEW)), 409, "EMAIL_SHARE_LIMIT");
        // the proof still holds: another address without starting again
        String free = fresh("free");
        clock.advance(Duration.ofSeconds(1));
        enter(me, free).andExpect(status().isOk());
        finish(me, free, codeTo(free, NEW)).andExpect(status().isOk());
    }

    /** AC-8.10: a committee person cannot take an address that a resident has. */
    @Test
    void aCommitteePersonNeedsAnAddressOfHisOwn() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        LoggedIn resident = login.active(admin.society(), Set.of(Role.OWNER));
        String code = upToTheNewCode(admin, addressOf(resident));
        refused(finish(admin, addressOf(resident), code), 409, "EMAIL_COMMITTEE_SHARED");
        String own = fresh("admin");
        clock.advance(Duration.ofSeconds(1));
        enter(admin, own).andExpect(status().isOk());
        finish(admin, own, codeTo(own, NEW)).andExpect(status().isOk());
        nts.process(admin.society().getId());
        assertThat(nts.inboxOf(resident.member().getId())).isEmpty();
    }

    /** BR-7: a person without an address needs only the new mailbox. */
    @Test
    void aPersonWithoutAnAddressProvesOnlyTheNewOne() throws Exception {
        LoggedIn me = owner();
        TestPeople.withoutAddress(owner, me.person().getId());
        state(me).andExpect(jsonPath("$.step").value("ENTER_NEW")).andExpect(jsonPath("$.hasAddress").value(false));
        start(me).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("ENTER_NEW"));
        assertThat(email.calls()).isEmpty();
        refused(prove(me, "123456"), 400, "EMAIL_CODE_NOT_VALID");
        String address = fresh("first");
        refused(finish(me, address, "123456"), 400, "EMAIL_CODE_NOT_VALID");
        enter(me, address).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("PROVE_NEW"));
        finish(me, address, codeTo(address, NEW)).andExpect(status().isOk()).andExpect(jsonPath("$.emailConfirmed").value(true));
        assertThat(audits(me, "EMAIL_SET")).singleElement().satisfies(a -> assertThat(a.get("old")).isNull());
        assertThat(audits(me, "EMAIL_CHANGED")).isEmpty();
        assertThat(email.calls()).extracting(m -> m.type()).containsExactly(NEW, "LOGIN_EMAIL_CHANGED_NEW");
        assertThat(owner.queryForObject("select email_exempt from person where id = ?", Boolean.class, me.person().getId())).isFalse();
    }

    /** From before F-025: a stored text that is no address gets no code, and there is still no way round step one. */
    @Test
    void aStoredTextThatIsNoAddressCannotBeProved() throws Exception {
        LoggedIn me = owner();
        owner.update("update person set email = 'asha at home' where id = ?", me.person().getId());
        refused(start(me), 409, "EMAIL_CHANGE_NOT_PROVED");
        refused(enter(me, fresh("new")), 409, "EMAIL_CHANGE_NOT_PROVED");
        assertThat(email.calls()).isEmpty();
    }

    /** AC-8.4: stopping ends the codes and the proof; starting again too. */
    @Test
    void aCancelledChangeIsOver() throws Exception {
        LoggedIn me = owner();
        String address = fresh("new");
        String code = upToTheNewCode(me, address);
        cancel(me).andExpect(status().isNoContent());
        state(me).andExpect(jsonPath("$.step").value("NONE"));
        refused(finish(me, address, code), 409, "EMAIL_CHANGE_NOT_PROVED");
        clock.advance(Duration.ofSeconds(1));
        upToTheNewAddress(me);
        clock.advance(Duration.ofSeconds(1));
        start(me).andExpect(jsonPath("$.step").value("PROVE_CURRENT")).andExpect(jsonPath("$.proofValidUntil").doesNotExist());
        refused(enter(me, address), 409, "EMAIL_CHANGE_NOT_PROVED");
    }

    /** AC-8.12: two devices are at the last step at the same moment: one wins, the other is told to reload, and nothing of its change counts. */
    @Test
    void ofTwoChangesOneWins() throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(2)) {
            for (int round = 0; round < 25; round++) {
                LoggedIn web = owner();
                LoggedIn phone = anotherSession(web, "MOBILE");
                List<LoggedIn> sessions = List.of(web, phone);
                List<String> addresses = List.of(fresh("web"), fresh("phone"));
                List<String> codes = new ArrayList<>();
                for (int i = 0; i < 2; i++) {
                    codes.add(upToTheNewCode(sessions.get(i), addresses.get(i)));
                    clock.advance(Duration.ofSeconds(1));
                }
                CyclicBarrier together = new CyclicBarrier(2);
                List<Future<String>> answers = new ArrayList<>();
                for (int i = 0; i < 2; i++) {
                    int n = i;
                    // the service itself: over HTTP the loser may already be stopped by the end of his session
                    answers.add(pool.submit(() -> SocietyContext.runAs(web.society().getId(), () -> {
                        try {
                            together.await();
                            service.finish(user(sessions.get(n)), addresses.get(n), codes.get(n));
                            return "won";
                        } catch (HspException e) {
                            return e.code().name();
                        } catch (Exception e) {
                            return e.toString();
                        }
                    })));
                }
                List<String> results = List.of(answers.get(0).get(), answers.get(1).get());
                assertThat(results).as("round " + round).containsExactlyInAnyOrder("won", "CONCURRENT_MODIFICATION");
                int winner = results.indexOf("won");
                assertThat(storedAddress(web)).isEqualTo(addresses.get(winner));
                me(sessions.get(winner)).andExpect(status().isOk());
                me(sessions.get(1 - winner)).andExpect(status().isUnauthorized());
                assertThat(audits(web, "EMAIL_CHANGED")).hasSize(1);
                assertThat(mailsTo(addresses.get(1 - winner), "LOGIN_EMAIL_CHANGED_NEW")).isEmpty();
            }
        }
    }

    @Test
    void aDeactivationStopsAnOpenChange() throws Exception {
        LoggedIn me = owner();
        String address = fresh("new");
        String code = upToTheNewCode(me, address);
        owner.update("update society_member set status = 'DEACTIVATED' where id = ?", me.member().getId());
        assertThatThrownBy(() -> SocietyContext.runAs(me.society().getId(), () -> service.finish(user(me), address, code))).hasMessageContaining("no access");
        assertThat(storedAddress(me)).isEqualTo(addressOf(me));
        assertThat(mvc.perform(get(CHANGE)).andReturn().getResponse().getStatus()).as("without a login").isEqualTo(401);
    }
}
