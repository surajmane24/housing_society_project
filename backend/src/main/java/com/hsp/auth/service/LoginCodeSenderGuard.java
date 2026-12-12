package com.hsp.auth.service;

import com.hsp.common.config.StartupSettingsGuard;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * AC-8.3: staging and production do not start without a sender that reaches real phones. F-002 has none, so they do
 * not start until the SMS work is done. The production tests use a stand-in sender that exists only in {@code src/test}.
 */
@Component
public class LoginCodeSenderGuard implements SmartInitializingSingleton {

    private final ObjectProvider<LoginCodeSender> senders;
    private final Environment environment;

    public LoginCodeSenderGuard(ObjectProvider<LoginCodeSender> senders, Environment environment) {
        this.senders = senders;
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (environment.containsProperty("hsp.command")) {
            return; // an operator command (set-up) sends no codes
        }
        List<String> problems = problems(senders.stream().toList(), StartupSettingsGuard.isStrict(environment));
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The server does not start because of its settings:\n - " + String.join("\n - ", problems));
        }
    }

    static List<String> problems(List<LoginCodeSender> senders, boolean strict) {
        if (strict && senders.stream().noneMatch(LoginCodeSender::deliversToRealPhones)) {
            return List.of("There is no login code sender that reaches real phones (needed outside local, test and dev)");
        }
        return List.of();
    }
}
