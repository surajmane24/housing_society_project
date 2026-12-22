package com.hsp.notification.delivery;

import com.hsp.common.config.StartupSettingsGuard;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * AC-19.3, design 7.3: staging and production (strict profiles) refuse to start with the recording push stand-in, which would swallow
 * every push, and with quiet hours switched off (BR-11; only tests switch them off). Same pattern as {@code LoginCodeSenderGuard}; the
 * e-mail half (mail catcher) is {@code NotificationChannelGuard} of slice B, which may take these checks over.
 */
@Component
public class PushChannelGuard implements SmartInitializingSingleton {

    private final Environment environment;

    public PushChannelGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (environment.containsProperty("hsp.command")) {
            return; // an operator command sends no pushes
        }
        List<String> problems = problems(environment.getProperty(PushConfiguration.MODE, PushProperties.PROVIDERS),
                environment.getProperty("hsp.notification.push.quiet-hours-enabled", "true"), StartupSettingsGuard.isStrict(environment));
        if (!problems.isEmpty()) {
            throw new IllegalStateException("The server does not start because of its settings:\n - " + String.join("\n - ", problems));
        }
    }

    static List<String> problems(String mode, String quietHoursEnabled, boolean strict) {
        List<String> out = new ArrayList<>();
        if (strict && PushProperties.RECORDING.equalsIgnoreCase(mode == null ? "" : mode.trim())) {
            out.add("hsp.notification.push.mode=recording only keeps pushes in memory (allowed in local, test and dev only)");
        }
        if (strict && "false".equalsIgnoreCase(quietHoursEnabled == null ? "" : quietHoursEnabled.trim())) {
            out.add("hsp.notification.push.quiet-hours-enabled=false is for tests only (quiet hours 22:00 to 07:00 are a rule, BR-11)");
        }
        return out;
    }
}
