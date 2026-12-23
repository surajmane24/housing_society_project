package com.hsp.common.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** AC-9.3, AC-2.13: two requests at the same moment. Here without the lock of a feature, so the file store stands alone. */
class FileAttachConcurrencyIT extends FileStorageSupport {

    /** Null when the action worked, else its exception. */
    private static List<Exception> together(List<Callable<?>> actions) throws Exception {
        CyclicBarrier start = new CyclicBarrier(actions.size());
        List<Future<Exception>> running = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(actions.size())) {
            for (Callable<?> action : actions) {
                running.add(pool.submit(() -> {
                    start.await();
                    try {
                        action.call();
                        return null;
                    } catch (Exception e) {
                        return e;
                    }
                }));
            }
        }
        List<Exception> out = new ArrayList<>();
        for (Future<Exception> f : running) {
            out.add(f.get());
        }
        return out;
    }

    @RepeatedTest(10)
    void oneFileForTwoRecordsHasOneWinner() throws Exception {
        LoggedIn a = treasurer();
        UUID file = pdf(a);
        OwnerRef first = expense();
        OwnerRef second = expense();
        List<Exception> results = together(List.of(() -> attach(a, first, file), () -> attach(a, second, file)));
        assertThat(results).filteredOn(e -> e == null).hasSize(1);
        assertThat(results).filteredOn(e -> e != null).singleElement()
                .isInstanceOfSatisfying(HspException.class, e -> assertThat(e.code()).isEqualTo(ErrorCode.FILE_NOT_FOUND));
        assertThat(filesOf(a, first).size() + filesOf(a, second).size()).isEqualTo(1);
    }

    /** Two saves of one record with a new file each: one place holds one file, whoever wins. */
    @RepeatedTest(10)
    void twoSavesOfOneRecordNeverShareAPlace() throws Exception {
        LoggedIn a = treasurer();
        OwnerRef owner = expense();
        UUID one = pdf(a);
        UUID two = pdf(a);
        List<Exception> results = together(List.of(() -> attach(a, owner, one), () -> attach(a, owner, two)));
        // together: the unique index refuses one (409 for the user); one after the other: the later save wins
        assertThat(results).filteredOn(e -> e != null).hasSizeLessThanOrEqualTo(1).allSatisfy(e -> assertThat(e).isInstanceOf(DataIntegrityViolationException.class)
                .hasStackTraceContaining("ux_stored_file_owner_position"));
        assertThat(filesOf(a, owner)).hasSize(1).extracting(StoredFileInfo::position).containsExactly(1);
    }

    /** 26 uploads at once: exactly 20 get in. */
    @Test
    void theLimitHoldsForManyUploadsAtOnce() throws Exception {
        LoggedIn a = treasurer();
        List<Callable<?>> uploads = new ArrayList<>();
        for (int i = 0; i < 26; i++) {
            byte[] pdf = TestPhotos.pdf("bill " + i);
            uploads.add(() -> upload(a, pdf));
        }
        List<Exception> results = together(uploads);
        assertThat(results).filteredOn(e -> e == null).hasSize(20);
        assertThat(results).filteredOn(e -> e != null).allSatisfy(e ->
                assertThat(((HspException) e).code()).isEqualTo(ErrorCode.FILE_LIMIT_REACHED));
        assertThat(keysOf(a)).hasSize(20);
    }
}
