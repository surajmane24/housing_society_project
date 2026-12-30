package com.hsp.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.limit.LimitRows;
import com.hsp.common.security.Role;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** AC-B004.2: six previews of a bill run in a minute for one person. */
class BillRunPreviewLimitIT extends TimeTravelSupport {

    @Test
    void theSeventhPreviewInAMinuteIsRefused() throws Exception {
        society("LP", 1, "1000.00", LocalDate.of(2026, 11, 30), YearMonth.of(2026, 12), null);
        day(LocalDate.of(2026, 12, 1));
        String path = "/api/v1/bill-runs/preview?month=2026-12";
        for (int i = 0; i < 6; i++) {
            preview(YearMonth.of(2026, 12));
        }
        api.get(admin, path).andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.limit").value("bill-run-preview"));
        api.get(login.active(admin.society(), Set.of(Role.SOCIETY_ADMIN)), path).andExpect(status().isOk());
        // the bills themselves can be made, and a minute later the preview works again
        run(YearMonth.of(2026, 12));
        clock.advance(Duration.ofSeconds(61));
        api.get(admin, path).andExpect(r -> assertThat(r.getResponse().getStatus()).isNotEqualTo(429));
        assertThat(LimitRows.recorded(admin.society().getId())).containsExactly("bill-run-preview");
    }
}
