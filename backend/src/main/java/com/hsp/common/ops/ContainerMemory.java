package com.hsp.common.ops;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

/**
 * The memory of the container this server runs in, as Linux counts it (cgroup v2). Without a container limit the limit comes from {@code HSP_MEMORY_LIMIT_MB}, and without
 * figures of a container the memory of this process is taken. File contents that Linux only keeps because there is room ({@code inactive_file}) are not counted: they
 * are given back before a server is stopped, and the load tests of the README measured without them ({@code docker stats}).
 */
final class ContainerMemory {

    record Sample(long usedMb, long limitMb) {}

    private static final long MB = 1024 * 1024;

    private final Path cgroup;
    private final Path status;
    private final int limitMb;

    ContainerMemory(int limitMb) {
        this(Path.of("/sys/fs/cgroup"), Path.of("/proc/self/status"), limitMb);
    }

    /** For tests: other files. */
    ContainerMemory(Path cgroup, Path status, int limitMb) {
        this.cgroup = cgroup;
        this.status = status;
        this.limitMb = limitMb;
    }

    /** Empty when there is no limit or nothing to read, for example on Windows. */
    Optional<Sample> read() {
        try {
            Optional<Long> max = number(cgroup.resolve("memory.max")).map(b -> b / MB);
            Optional<Long> limit = max.isPresent() ? max : limitMb > 0 ? Optional.of((long) limitMb) : Optional.empty();
            Optional<Long> used = used();
            return limit.isEmpty() || used.isEmpty() ? Optional.empty() : Optional.of(new Sample(used.get(), limit.get()));
        } catch (IOException | NumberFormatException e) {
            return Optional.empty();
        }
    }

    private Optional<Long> used() throws IOException {
        Optional<Long> current = number(cgroup.resolve("memory.current"));
        if (current.isPresent()) {
            long cache = line(cgroup.resolve("memory.stat"), "inactive_file ").orElse(0L);
            return Optional.of(Math.max(0, current.get() - cache) / MB);
        }
        return line(status, "VmRSS:").map(kb -> kb / 1024);
    }

    /** "max" is no limit. */
    private static Optional<Long> number(Path file) throws IOException {
        if (!Files.isReadable(file)) {
            return Optional.empty();
        }
        String text = Files.readString(file).strip();
        return text.equals("max") ? Optional.empty() : Optional.of(Long.valueOf(text));
    }

    private static Optional<Long> line(Path file, String name) throws IOException {
        if (!Files.isReadable(file)) {
            return Optional.empty();
        }
        return Files.readAllLines(file).stream().filter(l -> l.startsWith(name)).findFirst().map(l -> Long.valueOf(l.substring(name.length()).replaceAll("[^0-9]", "")));
    }
}
