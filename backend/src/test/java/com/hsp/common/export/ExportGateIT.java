package com.hsp.common.export;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.entity.HspRepository;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.export.ExportGate.Content;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Role;
import com.hsp.common.storage.internal.FilePurgeJob;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.testsupport.AbstractIntegrationTest;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.OwnerJdbc;
import com.hsp.common.testsupport.TestLogin;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.flat.entity.Wing;
import com.hsp.flat.repository.WingRepository;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/** F-012 T-18 on a real database: one snapshot (R-2), the limits over two servers, and what a file leaves behind (AC-11.3, 11.6 to 11.8, 11.11). */
@ExtendWith(OutputCaptureExtension.class)
class ExportGateIT extends AbstractIntegrationTest {

    @Autowired ExportGate gate;
    @Autowired ExportProperties properties;
    @Autowired PlatformTransactionManager transactions;
    @Autowired AdvisoryLock locks;
    @Autowired ExportTries tries;
    @Autowired AuditLog audit;
    @Autowired ExportNames names;
    @Autowired MutableClock clock;
    @Autowired JdbcClient jdbc;
    @Autowired WingRepository wings;
    @Autowired TestLogin login;
    @Autowired FilePurgeJob purge;
    @Autowired TransactionTemplate tx;

    private final JdbcTemplate owner = OwnerJdbc.template();
    private LoggedIn asha;

    @BeforeEach
    void setUp() {
        asha = login.active(Set.of(Role.TREASURER));
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private static CurrentUser user(LoggedIn in) {
        return new CurrentUser(in.person().getId(), in.member().getId(), in.society().getId(), in.sessionId(), Set.of());
    }

    private ExportedFile make(ExportGate server, LoggedIn who, Supplier<Content> work) {
        return SocietyContext.runAs(who.society().getId(), () -> server.make(user(who), ExportKind.DUES, ExportFormat.XLSX, work));
    }

    private ExportedFile make(LoggedIn who) {
        return make(gate, who, ExportSupport::content);
    }

    private ExportGate anotherServer() {
        return new ExportGate(properties, transactions, locks, tries, audit, names, clock);
    }

    private UUID wing(LoggedIn who, String code) {
        UUID id = UUID.randomUUID();
        owner.update("insert into wing (id, society_id, created_at, created_by, updated_at, updated_by, code) values (?, ?, now(), 'test', now(), 'test', ?)", id, who.society().getId(), code);
        return id;
    }

    private int files(LoggedIn who) {
        return owner.queryForObject("select count(*) from export_attempt where society_id = ? and member_id = ?", Integer.class, who.society().getId(), who.member().getId());
    }

    private List<Map<String, Object>> auditRows(LoggedIn who) {
        return owner.queryForList("select actor, target_type, detail::text as detail from audit_log where action = 'EXPORT' and society_id = ?", who.society().getId());
    }

    private static void refused(ErrorCode code, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(HspException.class, e -> assertThat(e.code()).isEqualTo(code));
    }

    /** R-2, E-18, D-9: the society is bound as in every other transaction, and nothing that others commit meanwhile is seen, by the entity manager or by direct SQL. */
    @Test
    void aFileSeesOneMomentAndOnlyItsSociety() {
        LoggedIn other = login.active(Set.of(Role.TREASURER));
        wing(asha, "A");
        wing(other, "Z");
        List<Object> seen = new ArrayList<>();
        make(gate, asha, () -> {
            seen.add(jdbc.sql("show transaction_isolation").query(String.class).single());
            seen.add(wings.findAll().stream().map(Wing::getCode).toList());
            wing(asha, "B"); // committed on another connection
            seen.add(wings.count());
            seen.add(jdbc.sql("select count(*) from wing").query(Long.class).single());
            return ExportSupport.content();
        });
        assertThat(seen).containsExactly("repeatable read", List.of("A"), 1L, 1L);
        // the next transaction on the same pool is an ordinary one again
        assertThat(SocietyContext.<Object>runAs(asha.society().getId(), () -> tx.execute(s -> List.of(jdbc.sql("show transaction_isolation").query(String.class).single(), wings.count()))))
                .isEqualTo(List.of("read committed", 2L));
    }

    /** AC-11.3, AC-11.11. */
    @Test
    void aFileLeavesOneAuditRowOneCountAndOneLogLine(CapturedOutput out) {
        ExportedFile file = make(asha);
        assertThat(files(asha)).isEqualTo(1);
        assertThat(auditRows(asha)).singleElement().satisfies(r -> {
            assertThat(r.get("actor")).isNotNull();
            assertThat(r.get("target_type")).isEqualTo("export");
            assertThat((String) r.get("detail")).contains("\"report\": \"DUES\"").contains("\"format\": \"XLSX\"").contains("\"rows\": 1").contains("\"searchUsed\": true").contains("\"month\": \"2026-12\"")
                    .doesNotContain("2+2").doesNotContain("One").doesNotContain("0.10");
        });
        assertThat(out.getOut().lines().filter(l -> l.contains("Export DUES XLSX"))).singleElement().satisfies(l -> assertThat(l).contains("1 rows").contains(file.content().length + " bytes"));
        assertThat(out.getOut()).doesNotContain("=2+2").doesNotContain("Test report");
    }

    /** AC-11.3, E-20: also when the failure comes after the rows were read. */
    @Test
    void aRefusedOrFailedExportLeavesNothing() {
        assertThatThrownBy(() -> make(gate, asha, () -> {
            throw new IllegalStateException("broken by the test");
        })).isInstanceOf(IllegalStateException.class);
        // the renderer fails in the middle of the file: an amount that no cell can hold
        assertThatThrownBy(() -> make(gate, asha, () -> new Content(ExportSupport.document(List.of(ExportSupport.item("a", "1.00"), ExportSupport.item("b", "1.234"))), "r", null, 2, Map.of(), Map.of())))
                .isInstanceOf(IllegalArgumentException.class);
        refused(ErrorCode.EXPORT_TOO_LARGE, () -> make(gate, asha, () -> {
            gate.refuseTooLarge(ExportFormat.PDF, 2_001, 10_000);
            return ExportSupport.content();
        }));
        assertThat(files(asha)).isZero();
        assertThat(auditRows(asha)).isEmpty();
        make(asha);
        assertThat(files(asha)).isEqualTo(1);
    }

    /** AC-11.7 with two servers on one database. */
    @Test
    void theSamePersonOnASecondServerIsRefusedAndSomebodyElseIsNot() {
        LoggedIn other = login.active(Set.of(Role.TREASURER));
        ExportGate second = anotherServer();
        List<Object> answers = new ArrayList<>();
        make(gate, asha, () -> {
            answers.add(CompletableFuture.supplyAsync(() -> {
                try {
                    return make(second, asha, ExportSupport::content);
                } catch (HspException e) {
                    return e.code();
                }
            }).join());
            answers.add(CompletableFuture.supplyAsync(() -> make(second, other, ExportSupport::content)).join());
            return ExportSupport.content();
        });
        assertThat(answers.getFirst()).isEqualTo(ErrorCode.EXPORT_IN_PROGRESS);
        assertThat(answers.getLast()).isInstanceOf(ExportedFile.class);
        assertThat(files(asha)).isEqualTo(1);
        assertThat(make(second, asha, ExportSupport::content).content()).isNotEmpty();
    }

    /** AC-11.8, RF-1. */
    @Test
    void thirtyFilesAnHourAndThenTheWaitingTime() {
        for (int i = 0; i < 29; i++) {
            owner.update("insert into export_attempt (id, society_id, member_id, made_at) values (gen_random_uuid(), ?, ?, now() - interval '50 minutes' + make_interval(secs => ?))",
                    asha.society().getId(), asha.member().getId(), i);
        }
        owner.update("insert into export_attempt (id, society_id, member_id, made_at) values (gen_random_uuid(), ?, ?, now() - interval '61 minutes')", asha.society().getId(), asha.member().getId());
        make(asha); // the 30th of this hour
        assertThatThrownBy(() -> make(asha)).isInstanceOfSatisfying(HspException.class, e -> {
            assertThat(e.code()).isEqualTo(ErrorCode.RATE_LIMITED);
            assertThat(e.detailKey()).isEqualTo("error.RATE_LIMITED.exports");
            assertThat((Long) e.properties().get("retryAfterSeconds")).isBetween(560L, 602L);
        });
        assertThat(files(asha)).as("the refused one is not counted").isEqualTo(31);
        assertThat(auditRows(asha)).hasSize(1);
        make(login.active(asha.society(), Set.of(Role.SOCIETY_ADMIN))); // a colleague has a count of his own
        clock.advance(Duration.ofMinutes(11));
        make(asha);
    }

    /** RF-7: the hourly job removes what no limit looks at. */
    @Test
    void thePurgeKeeps24Hours() {
        make(asha);
        owner.update("insert into export_attempt (id, society_id, member_id, made_at) values (gen_random_uuid(), ?, ?, now() - interval '24 hours 1 minute')", asha.society().getId(), asha.member().getId());
        owner.update("insert into export_attempt (id, society_id, member_id, made_at) values (gen_random_uuid(), ?, ?, now() - interval '23 hours 59 minutes')", asha.society().getId(), asha.member().getId());
        purge.runOnce();
        assertThat(files(asha)).isEqualTo(2);
    }

    /** AC-13.2: row-level security, seen through the application's own connection. */
    @Test
    void theCountOfAnotherSocietyIsNotVisible() {
        LoggedIn other = login.active(Set.of(Role.TREASURER));
        make(asha);
        assertThat(seenBy(other)).isZero();
        assertThat(seenBy(asha)).isEqualTo(1);
        assertThatThrownBy(() -> SocietyContext.runAs(asha.society().getId(), () -> tx.execute(s -> jdbc.sql("delete from export_attempt").update()))).isInstanceOf(RuntimeException.class);
        assertThatThrownBy(() -> SocietyContext.runAs(asha.society().getId(), () -> tx.execute(s -> jdbc.sql("update export_attempt set made_at = now()").update()))).isInstanceOf(RuntimeException.class);
    }

    private int seenBy(LoggedIn who) {
        return SocietyContext.<Integer>runAs(who.society().getId(), () -> tx.execute(s -> jdbc.sql("select count(*) from export_attempt").query(Integer.class).single()));
    }

    /** AC-11.6: no stored file, and the temporary files of the spreadsheet writer are gone, also after a failure in the middle. */
    @Test
    void nothingOfAFileIsKept() throws Exception {
        int stored = owner.queryForObject("select count(*) from stored_file", Integer.class);
        Set<Path> before = temporary();
        List<ExportSupport.Item> many = Stream.generate(() -> ExportSupport.item("A row", "1.00")).limit(500).toList();
        make(gate, asha, () -> new Content(ExportSupport.document(many), "r", null, 500, Map.of(), Map.of()));
        List<ExportSupport.Item> broken = new ArrayList<>(many);
        broken.add(ExportSupport.item("b", "1.234"));
        assertThatThrownBy(() -> make(gate, asha, () -> new Content(ExportSupport.document(broken), "r", null, 501, Map.of(), Map.of()))).isInstanceOf(IllegalArgumentException.class);
        assertThat(temporary()).isSubsetOf(before);
        assertThat(owner.queryForObject("select count(*) from stored_file", Integer.class)).isEqualTo(stored);
    }

    private static Set<Path> temporary() throws Exception {
        Path folder = Path.of(System.getProperty("java.io.tmpdir"), "poifiles");
        if (!Files.isDirectory(folder)) {
            return Set.of();
        }
        try (Stream<Path> files = Files.list(folder)) {
            return files.collect(java.util.stream.Collectors.toSet());
        }
    }

    /** Design 5.6: every row once and in order, whatever the size of a step; the id decides between equal values. */
    @Test
    void readingInChunksGivesEveryRowOnce() {
        for (int i = 0; i < 25; i++) {
            wing(asha, "W" + (i < 10 ? "0" : "") + i);
        }
        owner.update("update wing set deleted_at = now(), deleted_by = 'test' where id = ?", wing(asha, "GONE"));
        HspRepository<Wing, UUID> repository = wings;
        for (int size : new int[] {1, 7, 25, 100}) {
            List<String> codes = new ArrayList<>();
            SocietyContext.runAs(asha.society().getId(), () -> tx.executeWithoutResult(s -> repository.inChunks((root, query, cb) -> cb.notEqual(root.get("code"), "W03"), Sort.by(Sort.Order.desc("code")), size)
                    .forEach(w -> codes.add(w.getCode()))));
            assertThat(codes).as("steps of %s", size).hasSize(24).doesNotHaveDuplicates().isSortedAccordingTo(java.util.Comparator.reverseOrder()).doesNotContain("W03");
        }
        List<UUID> equal = new ArrayList<>();
        SocietyContext.runAs(asha.society().getId(), () -> tx.executeWithoutResult(s -> repository.inChunks((root, query, cb) -> cb.conjunction(), Sort.by("createdBy"), 4).forEach(w -> equal.add(w.getId()))));
        assertThat(equal).hasSize(25).doesNotHaveDuplicates();
        Iterable<Wing> outside = SocietyContext.runAs(asha.society().getId(), () -> repository.inChunks((root, query, cb) -> cb.conjunction(), Sort.unsorted(), 4));
        assertThatThrownBy(() -> outside.iterator().hasNext()).isInstanceOf(IllegalStateException.class);
    }
}
