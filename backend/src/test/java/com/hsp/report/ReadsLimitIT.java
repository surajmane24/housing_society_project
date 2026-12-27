package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.limit.LimitRows;
import com.hsp.common.limit.LimitedRequest;
import com.hsp.common.limit.RequestLimit;
import com.hsp.common.security.Role;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/** AC-B004.4: 120 requests to the dashboard and the reports in a minute for one person, all counted together. */
class ReadsLimitIT extends ReportSupport {

    private static final List<String> ALL = List.of(COLLECTIONS, INCOME, COMPLAINTS, YEAR, STATISTICS, YEAR_FILE + "?format=xlsx", STATISTICS_FILE + "?format=xlsx");

    @Autowired @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping addresses;

    @Test
    void theDashboardAndTheReportsCountTogether() throws Exception {
        emptySociety();
        LimitRows.add(admin, "READS", 113, clock.instant(), Duration.ofSeconds(30));
        for (String path : ALL) {
            api.get(admin, path).andExpect(status().isOk());
        }
        assertThat(LimitRows.counted(admin, "READS")).isEqualTo(120);
        for (String path : ALL) {
            api.get(admin, path).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("reads"))
                    .andExpect(jsonPath("$.detail").value("Too many requests. Please wait a minute and try again."));
        }
        assertThat(LimitRows.recorded(societyId())).containsExactly("reads");
        api.get(login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN)), COLLECTIONS).andExpect(status().isOk());
        api.get(admin, "/api/v1/dues").andExpect(status().isOk()); // the lists are not part of it
        clock.advance(Duration.ofSeconds(61));
        api.get(admin, COLLECTIONS).andExpect(status().isOk());
    }

    @Test
    void aResidentUsesNoPlace() throws Exception {
        LoggedIn resident = login.active(Set.of(Role.OWNER));
        emptySociety();
        for (String path : ALL) {
            api.get(resident, path).andExpect(status().isForbidden());
        }
        assertThat(LimitRows.counted(resident, "READS")).isZero();
    }

    /** A new address under these two paths gets the limit too, or this test is red. */
    @Test
    void everyAddressOfTheDashboardAndTheReportsHasTheLimit() {
        List<HandlerMethod> all = addresses.getHandlerMethods().entrySet().stream()
                .filter(e -> e.getKey().getPatternValues().stream().anyMatch(p -> p.startsWith("/api/v1/dashboard") || p.startsWith("/api/v1/reports"))).map(java.util.Map.Entry::getValue).toList();
        assertThat(all).hasSizeGreaterThanOrEqualTo(ALL.size()).allSatisfy(m -> assertThat(m.getMethodAnnotation(RequestLimit.class)).as(m.toString()).isNotNull()
                .extracting(RequestLimit::value).isEqualTo(LimitedRequest.READS));
    }
}
