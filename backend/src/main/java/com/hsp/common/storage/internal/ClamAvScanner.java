package com.hsp.common.storage.internal;

import com.hsp.common.storage.FileScanner;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.channels.SelectionKey;
import java.nio.channels.Selector;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Asks a ClamAV service over the network (command {@code INSTREAM}; B-065). It fails safely: {@code CLEAN} needs the exact answer to a file that was sent
 * completely, and everything that goes wrong is {@code NOT_AVAILABLE}.
 *
 * <p>Two time limits for the whole question, not for each step, so a service that takes or gives a byte now and then holds nobody longer. That is why the
 * connection does not block: a blocking write has no time limit. They fit into the 150 seconds of the proxy (ADR-019).
 */
final class ClamAvScanner implements FileScanner {

    static final Duration CONNECT = Duration.ofSeconds(2);
    static final Duration ANSWER = Duration.ofSeconds(30);
    /** Java keeps memory outside the heap for the largest piece a thread has sent, so the pieces are small. */
    private static final int PIECE = 64 * 1024;
    private static final int LONGEST_ANSWER = 1024;

    private static final Logger log = LoggerFactory.getLogger(ClamAvScanner.class);

    private final String host;
    private final int port;
    private final Duration connect;
    private final Duration answer;

    ClamAvScanner(String host, int port) {
        this(host, port, CONNECT, ANSWER);
    }

    /** For tests: other time limits. */
    ClamAvScanner(String host, int port, Duration connect, Duration answer) {
        this.host = host;
        this.port = port;
        this.connect = connect;
        this.answer = answer;
    }

    @Override
    public Result scan(byte[] content) {
        Deque<ByteBuffer> question = new ArrayDeque<>();
        question.add(command("zINSTREAM"));
        for (int from = 0; from < content.length; from += PIECE) {
            int length = Math.min(PIECE, content.length - from);
            question.add(size(length));
            question.add(ByteBuffer.wrap(content, from, length));
        }
        question.add(size(0));
        String said = ask(question);
        if (said == null) {
            return Result.NOT_AVAILABLE;
        }
        if (said.equals("stream: OK")) {
            return Result.CLEAN;
        }
        if (said.startsWith("stream: ") && said.endsWith(" FOUND")) {
            return Result.INFECTED;
        }
        log.warn("Virus check: the scan service gave an answer that is no result; the PDF was not accepted");
        return Result.NOT_AVAILABLE;
    }

    @Override
    public boolean answers() {
        return "PONG".equals(ask(new ArrayDeque<>(java.util.List.of(command("zPING")))));
    }

    /** @return the answer, or null when there was none; the reason is in the log */
    private String ask(Deque<ByteBuffer> question) {
        try {
            return exchange(question);
        } catch (IOException | RuntimeException e) {
            log.warn("Virus check: no answer from the scan service ({}: {})", e.getClass().getSimpleName(), e.getMessage());
            return null;
        }
    }

    private String exchange(Deque<ByteBuffer> question) throws IOException {
        if (host.isEmpty()) {
            throw new IOException("HSP_SCAN_HOST is not set"); // an empty name would be this computer
        }
        InetSocketAddress address = new InetSocketAddress(host, port);
        if (address.isUnresolved()) {
            throw new IOException("its name is not known");
        }
        try (SocketChannel channel = SocketChannel.open(); Selector selector = Selector.open()) {
            channel.configureBlocking(false);
            SelectionKey key = channel.register(selector, SelectionKey.OP_CONNECT);
            long deadline = System.nanoTime() + connect.toNanos();
            if (!channel.connect(address)) {
                do {
                    await(selector, deadline, "no connection in time");
                } while (!channel.finishConnect());
            }
            deadline = System.nanoTime() + answer.toNanos();
            key.interestOps(SelectionKey.OP_READ | SelectionKey.OP_WRITE);
            ByteBuffer said = ByteBuffer.allocate(LONGEST_ANSWER);
            while (true) {
                await(selector, deadline, "no answer in time");
                if (key.isReadable()) {
                    int read = channel.read(said);
                    String whole = whole(said);
                    if (whole != null) {
                        if (!question.isEmpty()) {
                            throw new IOException("an answer before the whole file was sent");
                        }
                        return whole;
                    }
                    if (read < 0) {
                        throw new IOException("the connection ended without an answer");
                    }
                    if (!said.hasRemaining()) {
                        throw new IOException("the answer has no end");
                    }
                }
                if (key.isWritable() && !question.isEmpty()) {
                    channel.write(question.peek());
                    if (!question.peek().hasRemaining()) {
                        question.remove();
                    }
                    if (question.isEmpty()) {
                        key.interestOps(SelectionKey.OP_READ);
                    }
                }
            }
        }
    }

    private static void await(Selector selector, long deadline, String late) throws IOException {
        long left = deadline - System.nanoTime();
        if (left <= 0) {
            throw new IOException(late);
        }
        selector.select(left / 1_000_000 + 1);
        selector.selectedKeys().clear();
        if (Thread.currentThread().isInterrupted()) {
            throw new IOException("interrupted");
        }
    }

    /** The answer without its end mark (0), or null when the mark has not come yet. */
    private static String whole(ByteBuffer said) throws IOException {
        for (int i = 0; i < said.position(); i++) {
            if (said.get(i) == 0) {
                if (i + 1 < said.position()) {
                    throw new IOException("more than one answer");
                }
                return new String(said.array(), 0, i, StandardCharsets.US_ASCII);
            }
        }
        return null;
    }

    private static ByteBuffer command(String text) {
        return ByteBuffer.wrap((text + "\0").getBytes(StandardCharsets.US_ASCII));
    }

    private static ByteBuffer size(int bytes) {
        return ByteBuffer.allocate(4).putInt(bytes).flip();
    }
}
