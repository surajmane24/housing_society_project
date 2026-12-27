package com.hsp.common.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * F-025 AC-13.6: a start with strict settings that passes is not a permission to open the server to other people. The list is kept by hand in the
 * README; nothing here checks it.
 */
@Component
public class StartupNotice {

    static final String TEXT = "The start-up check looks at settings only. Before other people can reach this server, the list 'Before any server' in the "
            + "README must be done.";

    private static final Logger log = LoggerFactory.getLogger(StartupNotice.class);

    private final Environment environment;

    public StartupNotice(Environment environment) {
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void afterTheStart() {
        if (StartupSettingsGuard.isStrict(environment) && !environment.containsProperty("hsp.command")) {
            log.warn(TEXT);
        }
    }
}
