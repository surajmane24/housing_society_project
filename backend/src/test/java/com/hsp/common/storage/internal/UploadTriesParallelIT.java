package com.hsp.common.storage.internal;

import static org.assertj.core.api.Assertions.assertThat;

import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.storage.FileStorageService;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

/** B-063, F-009 AC-1.3: the count is exact when one person sends 20 files at the same moment, also through two servers. */
class UploadTriesParallelIT extends UploadTriesSupport {

    private static final byte[] NOT_A_FILE = {1, 2, 3};

    /** 20 requests at the same moment, five times; the servers take turns. The number of each answer. */
    private Map<ErrorCode, Integer> storm(LoggedIn who, List<FileStorageService> servers) throws Exception {
        Map<ErrorCode, Integer> answers = new TreeMap<>();
        for (int round = 0; round < 5; round++) {
            CyclicBarrier start = new CyclicBarrier(20);
            List<Future<ErrorCode>> all = new ArrayList<>();
            try (ExecutorService pool = Executors.newFixedThreadPool(20)) {
                for (int i = 0; i < 20; i++) {
                    FileStorageService server = servers.get(i % servers.size());
                    all.add(pool.submit(() -> {
                        start.await();
                        try {
                            upload(server, who, BILLS, NOT_A_FILE);
                            return null;
                        } catch (HspException e) {
                            return e.code();
                        }
                    }));
                }
            }
            for (Future<ErrorCode> f : all) {
                answers.merge(f.get(), 1, Integer::sum);
            }
        }
        return answers;
    }

    @Test
    void of100RequestsExactly60ReachTheCheckOneAfterTheOther() throws Exception {
        LoggedIn a = treasurer();
        CountingCheck check = countingCheck(Duration.ofSeconds(6));
        UploadTurns turns = new UploadTurns(Duration.ofSeconds(30));
        assertThat(storm(a, List.of(server(check, turns)))).isEqualTo(Map.of(ErrorCode.FILE_REFUSED, 60, ErrorCode.RATE_LIMITED, 40));
        assertThat(check.calls).hasValue(60);
        assertThat(check.most).as("files of one person at the same time").hasValue(1);
        assertThat(counted(a)).isEqualTo(60);
        assertThat(turns.inUse()).isZero();
    }

    @Test
    void twoServersOnOneDatabaseLetThrough60Together() throws Exception {
        LoggedIn a = treasurer();
        CountingCheck one = countingCheck(Duration.ofSeconds(6));
        CountingCheck two = countingCheck(Duration.ofSeconds(6));
        List<FileStorageService> servers = List.of(server(one, new UploadTurns(Duration.ofSeconds(30))), server(two, new UploadTurns(Duration.ofSeconds(30))));
        assertThat(storm(a, servers)).isEqualTo(Map.of(ErrorCode.FILE_REFUSED, 60, ErrorCode.RATE_LIMITED, 40));
        assertThat(one.calls.get() + two.calls.get()).isEqualTo(60);
        assertThat(one.calls).hasPositiveValue();
        assertThat(two.calls).hasPositiveValue();
        assertThat(counted(a)).isEqualTo(60);
    }
}
