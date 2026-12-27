package com.hsp.auth.service;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestPeople;
import com.hsp.people.entity.Member;
import com.hsp.people.entity.MemberStatus;
import com.hsp.people.store.AccessDirectory;
import com.hsp.people.store.AccessDirectory.LoginEmailReport;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.env.MockEnvironment;

/** F-025 AC-7.7: the two lines at the start, from the real function as the application role. The counting itself is in {@code V31PersonEmailIT}. */
class LoginReadinessReportIT extends AbstractIntegrationTest {

    @Autowired AccessDirectory directory;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    private List<ILoggingEvent> linesOf(MockEnvironment environment) {
        Logger logger = (Logger) LoggerFactory.getLogger(LoginReadinessReport.class);
        ListAppender<ILoggingEvent> lines = new ListAppender<>();
        lines.start();
        logger.addAppender(lines);
        try {
            new LoginReadinessReport(directory, environment).report();
        } finally {
            logger.detachAppender(lines);
        }
        return lines.list;
    }

    @Test
    void oneInfoAndOneErrorWithNumbersOnly() {
        LoginEmailReport before = directory.loginEmailReport();
        Member onlyAdmin = login.member(login.society(), TestLogin.randomMobile(), "Only Admin", Set.of(Role.SOCIETY_ADMIN), MemberStatus.ACTIVE);
        assertThat(directory.loginEmailReport()).isEqualTo(before);
        TestPeople.withoutAddress(jdbc, onlyAdmin.getPersonId());
        LoginEmailReport after = directory.loginEmailReport();
        assertThat(after).isEqualTo(new LoginEmailReport(before.peopleWithoutAddress() + 1, before.societiesWithoutAdmin() + 1));

        List<ILoggingEvent> lines = linesOf(new MockEnvironment());
        assertThat(lines).extracting(ILoggingEvent::getLevel).containsExactly(Level.INFO, Level.ERROR);
        assertThat(lines.get(0).getFormattedMessage()).startsWith(after.peopleWithoutAddress() + " ");
        assertThat(lines.get(1).getFormattedMessage()).startsWith(after.societiesWithoutAdmin() + " ");
        assertThat(lines).noneMatch(l -> l.getFormattedMessage().contains("Only Admin") || l.getFormattedMessage().contains("@")
                || l.getFormattedMessage().contains(onlyAdmin.getId().toString()));
        assertThat(linesOf(new MockEnvironment().withProperty("hsp.command", "setup"))).as("not for an operator command").isEmpty();
    }

    @Test
    void nothingIsWrittenWhenEverybodyCanLogIn() {
        AccessDirectory fine = org.mockito.Mockito.mock(AccessDirectory.class);
        org.mockito.Mockito.when(fine.loginEmailReport()).thenReturn(new LoginEmailReport(0, 0));
        Logger logger = (Logger) LoggerFactory.getLogger(LoginReadinessReport.class);
        ListAppender<ILoggingEvent> lines = new ListAppender<>();
        lines.start();
        logger.addAppender(lines);
        try {
            new LoginReadinessReport(fine, new MockEnvironment()).report();
        } finally {
            logger.detachAppender(lines);
        }
        assertThat(lines.list).isEmpty();
    }
}
