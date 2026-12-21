package com.hsp.notification.delivery;

import com.hsp.common.config.StartupSettingsGuard;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * AC-19.3, design 7.3: staging and production (strict profiles) refuse to start with the recording push stand-in, which would swallow
 * every push. Same pattern as {@code LoginCodeSenderGuard}; the e-mail half (mail catcher) is {@code NotificationChannelGuard} of
 * slice B, which may take this check over.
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
        String problem = problem(environment.getProperty(PushConfiguration.MODE, PushProperties.PROVIDERS), StartupSettingsGuard.isStrict(environment));
        if (problem != null) {
            throw new IllegalStateException("The server does not start because of its settings:\n - " + problem);
        }
    }

    static String problem(String mode, boolean strict) {
        if (strict && PushProperties.RECORDING.equalsIgnoreCase(mode == null ? "" : mode.trim())) {
            return "hsp.notification.push.mode=recording only keeps pushes in memory (allowed in local, test and dev only)";
        }
        return null;
    }
}
