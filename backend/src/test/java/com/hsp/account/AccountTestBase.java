package com.hsp.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.auth.service.AccessTokenService;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.AuthApi;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.RecordingLoginCodeSender;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.notification.RecordingSender;
import com.hsp.notification.api.ChannelSender.OutgoingMessage;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** What the tests of a changed login address share (F-025 slice D): the requests, and the mails by the address they went to. */
abstract class AccountTestBase extends AbstractIntegrationTest {

    static final String CHANGE = "/api/v1/me/login-email/change";
    static final String CURRENT = "EMAIL_CHANGE_CODE_CURRENT";
    static final String NEW = "EMAIL_CHANGE_CODE_NEW";
    private static final Pattern CODE = Pattern.compile("(?<![0-9])[0-9]{6}(?![0-9])");

    @Autowired MockMvc mvc;
    @Autowired AuthApi auth;
    @Autowired TestLogin login;
    @Autowired AccessTokenService tokens;
    @Autowired MutableClock clock;
    @Autowired NotificationTestSupport nts;
    @Autowired RecordingLoginCodeSender loginCodes;
    @Autowired @Qualifier("recordingEmailSender") RecordingSender email;
    final JdbcTemplate owner = OwnerJdbc.template();

    @BeforeEach
    @AfterEach
    void clean() {
        email.reset();
        clock.reset();
        // B-091: a code of a change takes its place of the day in the request; no test may leave a used-up day to the next one
        owner.update("delete from mail_daily_count");
    }

    static String fresh(String name) {
        return name + "." + UUID.randomUUID().toString().substring(0, 12) + "@example.in";
    }

    static String addressOf(LoggedIn in) {
        return TestPeople.emailOf(in.person().getMobile());
    }

    String storedAddress(LoggedIn in) {
        return owner.queryForObject("select email from person where id = ?", String.class, in.person().getId());
    }

    boolean confirmed(LoggedIn in) {
        return owner.queryForObject("select email_confirmed_at is not null from person where id = ?", Boolean.class, in.person().getId());
    }

    long version(LoggedIn in) {
        return owner.queryForObject("select version from society_member where id = ?", Long.class, in.member().getId());
    }

    /** The clock was moved: another access token for the SAME session. */
    LoggedIn sameSession(LoggedIn in) {
        return new LoggedIn(in.society(), in.person(), in.member(), in.sessionId(), "Bearer " + tokens.issue(in.person().getId(), in.sessionId()));
    }

    LoggedIn anotherSession(LoggedIn in, String client) {
        LoggedIn l = login.login(in.member(), client);
        return new LoggedIn(in.society(), in.person(), in.member(), l.sessionId(), l.bearer());
    }

    static CurrentUser user(LoggedIn in) {
        return new CurrentUser(in.person().getId(), in.member().getId(), in.member().getSocietyId(), in.sessionId(), Set.of(Permission.PROFILE_OWN));
    }

    ResultActions state(LoggedIn in) throws Exception {
        return mvc.perform(get(CHANGE).header("Authorization", in.bearer()));
    }

    ResultActions start(LoggedIn in) throws Exception {
        return mvc.perform(post(CHANGE).header("Authorization", in.bearer()));
    }

    ResultActions cancel(LoggedIn in) throws Exception {
        return mvc.perform(delete(CHANGE).header("Authorization", in.bearer()));
    }

    ResultActions send(LoggedIn in, String path, String body) throws Exception {
        return mvc.perform(post(CHANGE + path).header("Authorization", in.bearer()).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    ResultActions prove(LoggedIn in, String code) throws Exception {
        return send(in, "/current-code", "{\"code\":\"" + code + "\"}");
    }

    ResultActions enter(LoggedIn in, String address) throws Exception {
        return send(in, "/new-address", "{\"email\":\"" + address + "\"}");
    }

    ResultActions finish(LoggedIn in, String address, String code) throws Exception {
        return send(in, "/new-code", "{\"email\":\"" + address + "\",\"code\":\"" + code + "\"}");
    }

    ResultActions adminSets(LoggedIn admin, UUID member, String address, long version) throws Exception {
        return mvc.perform(put("/api/v1/people/" + member + "/login-email").header("Authorization", admin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + address + "\",\"version\":" + version + ",\"confirmed\":true}"));
    }

    ResultActions adminSets(LoggedIn admin, LoggedIn target, String address) throws Exception {
        return adminSets(admin, target.member().getId(), address, version(target));
    }

    ResultActions me(LoggedIn in) throws Exception {
        return mvc.perform(get("/api/v1/me").header("Authorization", in.bearer()));
    }

    void refused(ResultActions result, int status, String code) throws Exception {
        result.andExpect(status().is(status)).andExpect(jsonPath("$.code").value(code));
    }

    /** The mails of a type that went to this address, the oldest first. */
    List<OutgoingMessage> mailsTo(String address, String type) {
        return email.calls().stream().filter(m -> m.type().equals(type) && m.addressOverride() != null
                && m.addressOverride().normalised().equals(EmailAddress.normalise(address))).toList();
    }

    /** The code as the person reads it in the last mail of the type to this mailbox. */
    String codeTo(String address, String type) {
        List<OutgoingMessage> mails = mailsTo(address, type);
        assertThat(mails).as("a mail " + type).isNotEmpty();
        Matcher m = CODE.matcher(mails.getLast().body());
        assertThat(m.find()).as("six digits in the mail").isTrue();
        return m.group();
    }

    static String wrongOf(String code) {
        return code.equals("000000") ? "000001" : "000000";
    }

    /** Steps 1 and 2 done: the code of the new mailbox is on its way; returns it. */
    String upToTheNewCode(LoggedIn in, String address) throws Exception {
        upToTheNewAddress(in);
        enter(in, address).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("PROVE_NEW"));
        return codeTo(address, NEW);
    }

    void upToTheNewAddress(LoggedIn in) throws Exception {
        start(in).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("PROVE_CURRENT"));
        prove(in, codeTo(storedAddress(in), CURRENT)).andExpect(status().isOk()).andExpect(jsonPath("$.step").value("ENTER_NEW"));
    }

    List<Map<String, Object>> audits(LoggedIn target, String action) {
        return owner.queryForList("select actor, detail ->> 'path' as path, detail ->> 'reason' as reason, detail ->> 'oldHash' as old, detail ->> 'newHash' as new, "
                + "detail ->> 'confirmed' as confirmed, detail::text as text from audit_log where action = ? and target_id = ? order by occurred_at", action, target.member().getId());
    }

    /** B-120 (design 16.1, bound 4): at most three requests of a society wait for each other; whoever is refused presses again. */
    static int untilItsTurn(java.util.concurrent.Callable<org.springframework.mock.web.MockHttpServletResponse> press) throws Exception {
        for (int i = 0; ; i++) {
            var answer = press.call();
            if (answer.getStatus() != 429 || !answer.getContentAsString().contains("\"society-busy\"")) {
                return answer.getStatus();
            }
            assertThat(i).as("refused again and again").isLessThan(500);
            Thread.sleep(20);
        }
    }
}
