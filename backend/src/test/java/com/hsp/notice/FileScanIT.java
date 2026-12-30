package com.hsp.notice;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.storage.internal.FilePurgeJob;
import com.hsp.common.testsupport.ScriptedScanner;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestStorage;
import com.zaxxer.hikari.HikariDataSource;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;

/** B-065 (AC-B065.1 to .6) at the addresses of notices, expenses and complaints, with the stand-in for the scan service. The real one: {@code ClamAvScannerIT}. */
class FileScanIT extends NoticeApiSupport {

    private static final String BILLS = "/api/v1/expense-files";
    private static final String PHOTOS = "/api/v1/complaint-photos";
    private static final Map<String, List<String>> TEXTS = Map.of(
            "en", List.of("This PDF was refused by the virus check. It was not saved.",
                    "PDF files cannot be checked at the moment. Please try again later, or attach a photo (JPEG or PNG)."),
            "hi", List.of("वायरस जाँच ने यह PDF अस्वीकार कर दी। इसे सहेजा नहीं गया।", "अभी PDF फ़ाइलों की जाँच नहीं हो पा रही है। कृपया बाद में फिर कोशिश करें, या फ़ोटो (JPEG या PNG) जोड़ें।"),
            "mr", List.of("व्हायरस तपासणीने ही PDF नाकारली. ती जतन केली नाही.", "सध्या PDF फाइल तपासता येत नाहीत. कृपया नंतर पुन्हा प्रयत्न करा, किंवा फोटो (JPEG किंवा PNG) जोडा."));

    @Autowired ScriptedScanner scanner;
    @Autowired HikariDataSource pool;
    @Autowired FilePurgeJob purge;

    private final ExecutorService threads = Executors.newCachedThreadPool();

    @AfterEach
    void theScanServiceIsBack() {
        scanner.repair();
        threads.shutdownNow();
    }

    private ResultActions sendTo(String address, LoggedIn who, byte[] bytes, String language) throws Exception {
        return send(who, multipart(address).file(new MockMultipartFile("file", "Ramesh.pdf", "application/pdf", bytes)).header("Accept-Language", language));
    }

    /** One person who may attach PDFs at both addresses. */
    private LoggedIn admin() {
        return login.active(Set.of(Role.SOCIETY_ADMIN));
    }

    private int stored(LoggedIn who) {
        return db.queryForObject("select count(*) from stored_file where society_id = ?", Integer.class, who.society().getId());
    }

    private int tries(LoggedIn who) {
        return db.queryForObject("select count(*) from upload_attempt where society_id = ?", Integer.class, who.society().getId());
    }

    @ParameterizedTest
    @ValueSource(strings = {FILES, BILLS})
    void aCleanPdfIsCheckedAndStored(String address) throws Exception {
        LoggedIn a = admin();
        String id = read(sendTo(address, a, TestPhotos.pdf("clean"), "en").andExpect(status().isCreated()), "$.id");
        assertThat(db.queryForMap("select scan_result, scanned_at is not null as at_a_time from stored_file where id = ?::uuid", id))
                .containsEntry("scan_result", "CLEAN").containsEntry("at_a_time", true);
        String picture = read(sendTo(address, a, TestPhotos.png(5, 5), "en").andExpect(status().isCreated()), "$.id");
        assertThat(db.queryForMap("select scan_result, scanned_at from stored_file where id = ?::uuid", picture)).containsEntry("scan_result", null).containsEntry("scanned_at", null);
    }

    /** AC-B065.2, .4, .6: refused with its text, nothing stored, one record with who and when, and the try counts. */
    @ParameterizedTest
    @ValueSource(strings = {FILES, BILLS})
    void anInfectedPdfLeavesOnlyARecord(String address) throws Exception {
        LoggedIn a = admin();
        for (String language : TEXTS.keySet()) {
            refused(sendTo(address, a, TestPhotos.infectedPdf("Ramesh"), language), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").value("VIRUS"))
                    .andExpect(jsonPath("$.detail").value(TEXTS.get(language).getFirst()));
        }
        assertThat(stored(a)).isZero();
        assertThat(TestStorage.keys("files/" + a.society().getId())).isEmpty();
        assertThat(tries(a)).isEqualTo(3);
        List<Map<String, Object>> records = db.queryForList("select * from audit_log where society_id = ? and action = 'FILE_REFUSED_BY_SCAN'", a.society().getId());
        assertThat(records).hasSize(3).allSatisfy(r -> assertThat(r).containsEntry("actor", a.person().getId().toString()).containsEntry("target_type", "member")
                .containsEntry("target_id", a.member().getId()).containsEntry("detail", null).doesNotContainEntry("occurred_at", null));
        assertThat(records.toString()).doesNotContain("Ramesh", ".pdf");
    }

    /** AC-B065.3, .6: no PDF without the scan service; pictures as before; the try counts; no record of a find. */
    @ParameterizedTest
    @ValueSource(strings = {FILES, BILLS})
    void withoutTheScanServiceNoPdfButPictures(String address) throws Exception {
        LoggedIn a = admin();
        scanner.goAway();
        for (String language : TEXTS.keySet()) {
            refused(sendTo(address, a, TestPhotos.pdf("clean"), language), 503, "FILE_SCAN_UNAVAILABLE").andExpect(jsonPath("$.detail").value(TEXTS.get(language).getLast()));
        }
        assertThat(stored(a)).isZero();
        assertThat(TestStorage.keys("files/" + a.society().getId())).isEmpty();
        sendTo(address, a, TestPhotos.jpeg(40, 30), "en").andExpect(status().isCreated());
        sendTo(address, a, TestPhotos.png(40, 30), "en").andExpect(status().isCreated());
        assertThat(tries(a)).isEqualTo(5);
        assertThat(db.queryForObject("select count(*) from audit_log where society_id = ? and action = 'FILE_REFUSED_BY_SCAN'", Integer.class, a.society().getId())).isZero();
        scanner.repair();
        sendTo(address, a, TestPhotos.pdf("clean"), "en").andExpect(status().isCreated());
    }

    /** AC-B065.5: owner, tenant and family member, at each of the three addresses. A clean PDF is refused as well as an infected one, and the check is not even asked. */
    @Test
    void aResidentAttachesNoPdfAnywhere() throws Exception {
        LoggedIn a = admin();
        UUID flat = flat(a);
        LoggedIn owner = person(a, "Asha Rao", Role.OWNER);
        link(owner, flat, "OWNER", null);
        LoggedIn family = person(a, "Vijay Rao", Role.OWNER);
        link(family, flat, "FAMILY", null);
        LoggedIn tenant = person(a, "Neha Shah", Role.TENANT);
        link(tenant, flat(a), "TENANT", null);
        for (LoggedIn who : List.of(owner, family, tenant)) {
            for (byte[] pdf : List.of(TestPhotos.pdf("x"), TestPhotos.infectedPdf("x"))) {
                refused(sendTo(FILES, who, pdf, "en"), 403, "FORBIDDEN");
                refused(sendTo(BILLS, who, pdf, "en"), 403, "FORBIDDEN");
                sendTo(PHOTOS, who, pdf, "en").andExpect(status().is4xxClientError());
            }
        }
        refused(sendTo(PHOTOS, owner, TestPhotos.pdf("x"), "en"), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").value("TYPE"));
        assertThat(stored(a)).isZero();
        assertThat(db.queryForObject("select count(*) from audit_log where society_id = ? and action = 'FILE_REFUSED_BY_SCAN'", Integer.class, a.society().getId())).isZero();
    }

    /** D-20: a PDF from before the check stays: it can be read, attached to a changed notice, taken away and really deleted. */
    @Test
    void aPdfFromBeforeTheCheckStays() throws Exception {
        LoggedIn a = manager();
        String waiting = pdf(a);
        String old = pdf(a);
        String id = published(a, "fileIds", List.of(old));
        String before = "update stored_file set created_at = (select min(installed_on) from flyway_schema_history) - interval '1 day', scan_result = null, scanned_at = null where id = ?::uuid";
        assertThat(db.update(before, old)).isEqualTo(1);
        download(a, id, old).andExpect(status().isOk());
        change(a, id, 0, "fileIds", List.of(waiting, old)).andExpect(status().isOk()).andExpect(jsonPath("$.files.length()").value(2));
        download(a, id, old).andExpect(status().isOk());
        change(a, id, 1, "fileIds", List.of(waiting)).andExpect(status().isOk());
        purge.runOnce();
        assertThat(db.queryForObject("select status from stored_file where id = ?::uuid", String.class, old)).isEqualTo("PURGED");
    }

    /**
     * More people than the pool has connections wait for a slow scan at the same moment, several with three files. None of them holds a connection, and everybody
     * else, of the same society and of another one, uploads and reads as always. Nothing depends on the time: the scans end when the test says so.
     */
    @Test
    void slowScansHoldNoConnectionAndNobodyElse() throws Exception {
        LoggedIn a = manager();
        LoggedIn colleague = person(a, "Ravi Kale", Role.COMMITTEE_MEMBER);
        LoggedIn elsewhere = manager();
        List<LoggedIn> slow = new ArrayList<>(List.of(a));
        int people = pool.getMaximumPoolSize() + 5;
        while (slow.size() < people) {
            slow.add(person(a, "Member " + slow.size(), Role.COMMITTEE_MEMBER));
        }
        scanner.holdSlowFiles();
        List<Future<Integer>> scans = new ArrayList<>();
        for (LoggedIn who : slow) {
            scans.add(upload(who));
        }
        for (int i = 0; scanner.waiting() < people || pool.getHikariPoolMXBean().getActiveConnections() > 0; i++) {
            assertThat(i).as("%d of %d wait, %d connections in use", scanner.waiting(), people, pool.getHikariPoolMXBean().getActiveConnections()).isLessThan(3000);
            Thread.sleep(10);
        }
        assertThat(pool.getHikariPoolMXBean().getThreadsAwaitingConnection()).isZero();

        // his second and third file wait for the first
        List<Future<Integer>> more = List.of(upload(a), upload(a));
        for (LoggedIn other : List.of(colleague, elsewhere)) {
            upload(other, "a.png", "image/png", TestPhotos.png(5, 5)).andExpect(status().isCreated());
            upload(other, "a.pdf", "application/pdf", TestPhotos.pdf("quick")).andExpect(status().isCreated());
        }
        send(a, org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(ALL)).andExpect(status().isOk());
        assertThat(scanner.waiting()).as("one file of a person at a time").isEqualTo(people);
        assertThat(stored(a)).as("nothing is stored before its check has ended").isEqualTo(2);

        scanner.repair();
        for (Future<Integer> f : scans) {
            assertThat(f.get(60, TimeUnit.SECONDS)).isEqualTo(201);
        }
        for (Future<Integer> f : more) {
            assertThat(f.get(60, TimeUnit.SECONDS)).as("after its turn, or refused after 5 seconds of waiting for it").isIn(201, 503);
        }
        assertThat(db.queryForObject("select count(*) from stored_file where society_id = ? and scan_result is distinct from 'CLEAN' and kind = 'PDF'", Integer.class, a.society().getId())).isZero();
    }

    private Future<Integer> upload(LoggedIn who) {
        return threads.submit(() -> upload(who, "a.pdf", "application/pdf", TestPhotos.pdf(ScriptedScanner.SLOW + UUID.randomUUID())).andReturn().getResponse().getStatus());
    }
}
