package com.hsp.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.testsupport.OwnerJdbc;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;

/** B-083 through the address: a file that is not ready within the time limit (here 1 second, not 120) says so in the language of the person, and the try counts. */
@TestPropertySource(properties = "hsp.export.time-limit=1s")
class ExportTimeLimitIT extends ReportSupport {

    private static final List<String> LANGUAGES = List.of("en", "hi", "mr");
    private static final List<String> SHORTER_PERIOD = List.of("Making this file took too long. Please choose a shorter period.", "यह फ़ाइल बनाने में बहुत समय लगा। कृपया छोटी अवधि चुनें।",
            "ही फाइल तयार करायला खूप वेळ लागला. कृपया कमी कालावधी निवडा.");
    private static final List<String> NO_PERIOD = List.of("Making this file took too long. Please try again in a few minutes.", "यह फ़ाइल बनाने में बहुत समय लगा। कृपया कुछ मिनट बाद फिर कोशिश करें।",
            "ही फाइल तयार करायला खूप वेळ लागला. कृपया काही मिनिटांनी पुन्हा प्रयत्न करा.");

    /** While somebody holds the whole table, a read of it waits until its time is over. */
    private void tooSlow(String table, String path, List<String> texts, String reason) throws Exception {
        int before = counted();
        try (Connection holder = OwnerJdbc.dataSource().getConnection(); Statement lock = holder.createStatement()) {
            holder.setAutoCommit(false);
            try {
                lock.execute("lock table " + table + " in access exclusive mode");
                for (int i = 0; i < LANGUAGES.size(); i++) {
                    var answer = mvc.perform(get(path).header("Authorization", admin.bearer()).header("Accept-Language", LANGUAGES.get(i))).andExpect(status().isUnprocessableContent())
                            .andExpect(jsonPath("$.code").value("EXPORT_TOOK_TOO_LONG")).andExpect(reason == null ? jsonPath("$.reason").doesNotExist() : jsonPath("$.reason").value(reason)).andReturn();
                    assertThat((String) at(answer.getResponse().getContentAsString(StandardCharsets.UTF_8), "$.detail")).isEqualTo(texts.get(i));
                }
            } finally {
                holder.rollback();
                holder.setAutoCommit(true);
            }
        }
        assertThat(counted()).as("each try counts").isEqualTo(before + LANGUAGES.size());
        assertThat(exports()).as("no file, no audit row").isEmpty();
    }

    private int counted() {
        return owner.queryForObject("select count(*) from export_attempt where member_id = ?", Integer.class, admin.member().getId());
    }

    @Test
    void aSlowFileSaysSoAndCounts() throws Exception {
        emptySociety();
        tooSlow("expense", EXPENSES_FILE + "?format=xlsx&month=2026-12", SHORTER_PERIOD, null);
        tooSlow("payment", PAYMENTS_FILE + "?format=xlsx&receivedFrom=2026-12-01&receivedTo=2026-12-31", SHORTER_PERIOD, null);
        tooSlow("complaint", STATISTICS_FILE + "?format=pdf&month=2026-12", SHORTER_PERIOD, null);
        tooSlow("flat_due", DUES_FILE + "?format=xlsx", NO_PERIOD, "NO_PERIOD");
        tooSlow("wing", "/api/v1/flats/export", NO_PERIOD, "NO_PERIOD");
        tooSlow("payment", YEAR_FILE + "?format=xlsx", NO_PERIOD, "NO_PERIOD");
    }
}
