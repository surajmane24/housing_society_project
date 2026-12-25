package com.hsp.common.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.lang.management.BufferPoolMXBean;
import java.lang.management.ManagementFactory;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockMultipartFile;

/** B-061: reading an upload leaves nothing large behind in the thread that read it. */
class UploadBytesTest {

    private static final int THREADS = 24;
    private static final long MOST = 2 * 1024 * 1024;

    @TempDir Path folder;

    /** Like an upload of the server: the content is a file on the disk. A {@link MockMultipartFile} alone is in memory and cannot show the fault. */
    private static final class OnDisk extends MockMultipartFile {
        private final Path path;
        private final long announced;

        OnDisk(Path path, long announced) {
            super("file", new byte[0]);
            this.path = path;
            this.announced = announced;
        }

        @Override
        public long getSize() {
            return announced;
        }

        @Override
        public InputStream getInputStream() throws IOException {
            return Files.newInputStream(path);
        }
    }

    private byte[] content(int length) {
        byte[] bytes = new byte[length];
        new Random(length).nextBytes(bytes);
        return bytes;
    }

    private OnDisk onDisk(byte[] bytes, long announced) throws IOException {
        return new OnDisk(Files.write(folder.resolve("upload.tmp"), bytes), announced);
    }

    private static long directMemory() {
        return ManagementFactory.getPlatformMXBeans(BufferPoolMXBean.class).stream().filter(p -> p.getName().equals("direct")).findFirst().orElseThrow().getMemoryUsed();
    }

    @Test
    void manyThreadsKeepNoLargeBuffer() throws Exception {
        byte[] sent = content(5 * 1024 * 1024);
        OnDisk file = onDisk(sent, sent.length);
        CountDownLatch measured = new CountDownLatch(1);
        CountDownLatch read = new CountDownLatch(THREADS);
        ExecutorService threads = Executors.newFixedThreadPool(THREADS);
        try {
            long before = directMemory();
            List<Future<byte[]>> results = new ArrayList<>();
            for (int i = 0; i < THREADS; i++) {
                results.add(threads.submit(() -> {
                    try {
                        return UploadBytes.read(file);
                    } finally {
                        read.countDown();
                        measured.await(); // the thread stays alive, as a request thread does
                    }
                }));
            }
            read.await();
            long grown = directMemory() - before;
            measured.countDown();
            for (Future<byte[]> result : results) {
                assertThat(result.get()).isEqualTo(sent);
            }
            assertThat(grown).as("bytes kept outside the heap by %d threads", THREADS).isLessThan(MOST);
        } finally {
            measured.countDown();
            threads.shutdownNow();
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1, 8191, 8192, 8193, 100_000})
    void everyByteInItsPlace(int length) throws IOException {
        byte[] sent = content(length);
        assertThat(UploadBytes.read(onDisk(sent, length))).isEqualTo(sent);
        assertThat(UploadBytes.read(new MockMultipartFile("file", sent))).isEqualTo(sent);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 10, 49_999, 50_001, 200_000})
    void anotherSizeThanAnnounced(int announced) throws IOException {
        byte[] sent = content(50_000);
        assertThat(UploadBytes.read(onDisk(sent, announced))).isEqualTo(sent);
    }
}
