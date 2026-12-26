package com.hsp.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.auth.service.LoginCodeSender;
import com.hsp.auth.service.LoginCodeSenderGuard;
import com.hsp.auth.service.MailCatcherLoginCodeSender;
import java.lang.reflect.Method;
import java.util.List;
import org.junit.jupiter.api.Test;

/** AC-8.3: strict mode needs a sender that reaches real phones; F-002 has none, so staging and production do not start. */
class LoginCodeSenderGuardTest {

    private static final LoginCodeSender REAL = new LoginCodeSender() {
        public Result send(com.hsp.auth.service.LoginCodeMail mail) {
            return Result.OK;
        }

        public boolean deliversToRealPhones() {
            return true;
        }
    };

    @SuppressWarnings("unchecked")
    private static List<String> problems(List<LoginCodeSender> senders, boolean strict) throws Exception {
        Method m = LoginCodeSenderGuard.class.getDeclaredMethod("problems", List.class, boolean.class);
        m.setAccessible(true);
        return (List<String>) m.invoke(null, senders, strict);
    }

    @Test
    void strictModeWithoutARealSenderIsRefused() throws Exception {
        assertThat(problems(List.of(), true)).hasSize(1);
        assertThat(problems(List.of(new MailCatcherLoginCodeSender(null)), true)).hasSize(1);
    }

    @Test
    void strictModeWithARealSenderAndLocalModesPass() throws Exception {
        assertThat(problems(List.of(REAL), true)).isEmpty();
        assertThat(problems(List.of(new MailCatcherLoginCodeSender(null)), false)).isEmpty();
        assertThat(new MailCatcherLoginCodeSender(null).deliversToRealPhones()).isFalse();
    }
}
