package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.storage.FileKind;
import com.hsp.common.storage.FileScanner.Result;
import com.hsp.common.storage.FileStorageService;
import com.hsp.common.storage.StoredFileInfo;
import com.hsp.common.testsupport.TestImages;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIf;
import org.testcontainers.containers.ContainerLaunchException;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.AbstractWaitStrategy;
import org.testcontainers.utility.MountableFile;

/**
 * B-065 (AC-B065.1 to .4) with the real scan service, its settings of {@code infra/server} and the signatures of its image; it downloads nothing. It needs about 1 GB of
 * memory: in CI always, on a developer's computer only with {@code HSP_TEST_SCAN=1}.
 */
@EnabledIf("wanted")
class ClamAvScannerIT extends UploadTriesSupport {

    private static GenericContainer<?> service;

    static boolean wanted() {
        return "true".equals(System.getenv("CI")) || "1".equals(System.getenv("HSP_TEST_SCAN"));
    }

    @BeforeAll
    static void start() {
        service = new GenericContainer<>(TestImages.SCAN)
                .withCopyFileToContainer(MountableFile.forHostPath(Path.of("../infra/server/clamav/clamd.conf")), "/etc/clamav/clamd.conf")
                .withCreateContainerCmdModifier(c -> c.withEntrypoint("clamd", "--foreground").withUser("clamav").getHostConfig().withMemory(2048L * 1024 * 1024))
                .withExposedPorts(3310)
                .waitingFor(new UntilItAnswers().withStartupTimeout(Duration.ofMinutes(4)));
        service.start();
    }

    /**
     * B-143: an open port is not enough. Docker takes a connection for the container before {@code clamd} listens, and ends it without an answer; the library found the
     * port open once after 5.3 s, when the signatures were probably still being read (7 to 12 s in all other runs). So the service is asked itself until it answers once.
     * From then on it must answer every time: the test asks without a second try.
     */
    private static final class UntilItAnswers extends AbstractWaitStrategy {
        @Override
        protected void waitUntilReady() {
            ClamAvScanner scan = new ClamAvScanner("127.0.0.1", waitStrategyTarget.getMappedPort(3310));
            long end = System.nanoTime() + startupTimeout.toNanos();
            while (!scan.answers()) {
                if (!waitStrategyTarget.isRunning() || System.nanoTime() > end) {
                    throw new ContainerLaunchException("The scan service did not answer. " + stateOfTheService());
                }
                try {
                    Thread.sleep(250);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new ContainerLaunchException("interrupted", e);
                }
            }
        }
    }

    /** For a failure that explains itself: does it run, was it stopped for its memory, and what it said last. */
    private static String stateOfTheService() {
        var state = service.getCurrentContainerInfo().getState();
        String said = service.getLogs();
        return "Running: %s, exit code: %s, out of memory: %s. Its last lines:%n%s"
                .formatted(state.getRunning(), state.getExitCodeLong(), state.getOOMKilled(), said.substring(Math.max(0, said.length() - 2000)));
    }

    @AfterAll
    static void stop() {
        service.stop();
    }

    @Test
    void aCleanPdfIsStoredAndAnInfectedOneLeavesNothing() {
        ClamAvScanner scan = new ClamAvScanner("127.0.0.1", service.getMappedPort(3310));
        FileStorageService server = new FileStorageService(files, store, countingCheck(ImageCleaner.DECODE_LIMIT), locks, tx, clock, properties, tries, new UploadTurns(), scan, audit);
        LoggedIn a = treasurer();
        assertThat(scan.answers()).as(ClamAvScannerIT::stateOfTheService).isTrue();

        byte[] large = Arrays.copyOf(TestPhotos.pdf("clean"), 5 * 1024 * 1024);
        byte[] end = "\n%%EOF\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        System.arraycopy(end, 0, large, large.length - end.length, end.length);
        for (byte[] clean : new byte[][] {TestPhotos.pdf("small"), large}) {
            StoredFileInfo stored = upload(server, a, BILLS, clean);
            assertThat(stored.kind()).isEqualTo(FileKind.PDF);
            assertThat(row(stored.id())).containsEntry("scan_result", "CLEAN").doesNotContainEntry("scanned_at", null);
        }
        assertThat(refused(ErrorCode.FILE_REFUSED, () -> upload(server, a, BILLS, TestPhotos.infectedPdf("bill"))).properties()).containsEntry("reason", "VIRUS");
        assertThat(keysOf(a)).hasSize(2);
        assertThat(counted(a)).isEqualTo(3);

        // the service ends: no PDF any more, pictures as before
        service.stop();
        refused(ErrorCode.FILE_SCAN_UNAVAILABLE, () -> upload(server, a, BILLS, TestPhotos.pdf("later")));
        assertThat(scan.scan(new byte[10])).isEqualTo(Result.NOT_AVAILABLE);
        upload(server, a, BILLS, TestPhotos.jpeg(40, 30));
        upload(server, a, BILLS, TestPhotos.png(40, 30));
        assertThat(keysOf(a)).hasSize(4);
        assertThat(db.queryForObject("select count(*) from stored_file where society_id = ?", Integer.class, a.society().getId())).isEqualTo(4);
    }
}
