package com.hsp.flat;

import com.hsp.common.testsupport.OwnerJdbc;
import static com.hsp.flat.ImportFiles.file;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * AC-11.10: a file of the row limits (2,000 flats and 5,000 residents) is checked within 30 seconds and imported within 60 seconds on the
 * developer PC. The test writes the times and the heap use to the log (design 5.5 step 7, T-31) and keeps the limits of the AC.
 */
class FlatImportTimingIT extends AbstractIntegrationTest {

    private static final Logger log = LoggerFactory.getLogger(FlatImportTimingIT.class);

    @Autowired MockMvc mvc;
    @Autowired TestLogin login;
    JdbcTemplate jdbc = OwnerJdbc.template();

    @Test
    void twoThousandFlatsAndFiveThousandResidentsCheckInUnder30SecondsAndImportInUnder60() throws Exception {
        LoggedIn admin = login.active(Set.of(Role.SOCIETY_ADMIN));
        List<List<Object>> flats = new ArrayList<>();
        List<List<Object>> residents = new ArrayList<>();
        long number = 9_100_000_000L;
        for (int i = 0; i < 2000; i++) {
            String wing = "W" + (i / 200);
            String flat = String.valueOf(100 + i % 200);
            flats.add(ImportFiles.flat(wing, i % 200 == 0 ? "Wing " + wing : null, flat, i % 20, "2BHK", "Residential", 800 + i % 50, null, "Y"));
            residents.add(ImportFiles.resident(wing, flat, "Owner", null, "Owner " + i, "+91" + number++, "Y", "01-01-2020"));
            if (i % 2 == 0) {
                residents.add(ImportFiles.resident(wing, flat, "Tenant", null, "Tenant " + i, "+91" + number++, "Y", "01-06-2023"));
            }
            residents.add(ImportFiles.resident(wing, flat, "Family of owner", "Son", "Son " + i, "+91" + number++, "N", null));
        }
        // 2,000 owners + 1,000 tenants + 2,000 family = 5,000 rows
        assertThat(residents).hasSize(5000);
        byte[] f = file(flats, residents);
        Runtime rt = Runtime.getRuntime();
        System.gc();
        long heapBefore = rt.totalMemory() - rt.freeMemory();
        long t0 = System.nanoTime();
        String body = ImportFiles.preview(mvc, admin, f).andExpect(status().isOk()).andExpect(jsonPath("$.errorCount").value(0)).andExpect(jsonPath("$.counts.newFlats").value(2000))
                .andExpect(jsonPath("$.counts.newLinks").value(5000)).andReturn().getResponse().getContentAsString();
        long previewMs = (System.nanoTime() - t0) / 1_000_000;
        long heapAfterPreview = rt.totalMemory() - rt.freeMemory();
        String hash = com.jayway.jsonpath.JsonPath.read(body, "$.fileHash");
        long t1 = System.nanoTime();
        ImportFiles.run(mvc, admin, f, hash).andExpect(status().isOk()).andExpect(jsonPath("$.counts.newPeople").value(5000));
        long importMs = (System.nanoTime() - t1) / 1_000_000;
        long heapAfterImport = rt.totalMemory() - rt.freeMemory();
        log.info("TIMING import file bytes={} previewMs={} importMs={} heapMBBefore={} afterPreview={} afterImport={}", f.length, previewMs, importMs,
                heapBefore >> 20, heapAfterPreview >> 20, heapAfterImport >> 20);
        System.out.println("TIMING import file bytes=" + f.length + " previewMs=" + previewMs + " importMs=" + importMs + " heapMB before/afterPreview/afterImport="
                + (heapBefore >> 20) + "/" + (heapAfterPreview >> 20) + "/" + (heapAfterImport >> 20));
        assertThat(previewMs).as("AC-11.10 preview").isLessThan(30_000);
        assertThat(importMs).as("AC-11.10 import").isLessThan(60_000);
        assertThat(jdbc.queryForObject("select count(*) from flat where society_id = ?", Long.class, admin.society().getId())).isEqualTo(2000);
        assertThat(jdbc.queryForObject("select count(*) from flat_link where society_id = ?", Long.class, admin.society().getId())).isEqualTo(5000);
    }
}
