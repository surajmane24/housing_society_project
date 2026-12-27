package com.hsp.auth.service;

import com.hsp.people.store.AccessDirectory;
import com.hsp.people.store.AccessDirectory.LoginEmailReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Tells the operator at the start of the server who cannot log in for want of an e-mail address (F-025 AC-7.7). Numbers only: no name, no mobile
 * number, no address and no id. Nothing is written when everybody can log in, and nothing by an operator command.
 */
@Component
public class LoginReadinessReport {

    private static final Logger log = LoggerFactory.getLogger(LoginReadinessReport.class);

    private final AccessDirectory directory;
    private final Environment environment;

    public LoginReadinessReport(AccessDirectory directory, Environment environment) {
        this.directory = directory;
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void report() {
        if (environment.getProperty("hsp.command") != null) {
            return;
        }
        LoginEmailReport report = directory.loginEmailReport();
        if (report.peopleWithoutAddress() > 0) {
            log.info("{} invited or active people have no usable e-mail address and cannot log in until their Society Admin enters one", report.peopleWithoutAddress());
        }
        if (report.societiesWithoutAdmin() > 0) {
            log.error("{} societies have no invited or active Society Admin with a usable e-mail address: nobody can help their people to log in", report.societiesWithoutAdmin());
        }
    }
}
