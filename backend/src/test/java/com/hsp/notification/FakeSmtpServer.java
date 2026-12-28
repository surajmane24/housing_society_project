package com.hsp.notification;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * TEST ONLY: a tiny SMTP server that misbehaves on purpose, to prove that a message which may have been delivered is never sent again
 * (R-1, test report of slice A): after the message data it can stay silent (the client's read times out), refuse it with 451, or accept it.
 * {@link #stop()} closes the port, so a connection is refused.
 */
final class FakeSmtpServer {

    enum AfterData {
        /** No answer at all: the data was received and the client cannot know. */
        SILENT,
        /** 451: not taken, try later. */
        BUSY,
        /** 250: taken. */
        ACCEPT
    }

    private volatile AfterData mode = AfterData.ACCEPT;
    private volatile long acceptDelayMillis;
    private final AtomicInteger dataReceived = new AtomicInteger();
    private final AtomicInteger accepted = new AtomicInteger();
    private final List<Socket> open = new CopyOnWriteArrayList<>();
    private volatile ServerSocket server;
    private volatile Thread accepting;
    private int port;

    int start() throws IOException {
        server = new ServerSocket(port, 50, InetAddress.getLoopbackAddress());
        port = server.getLocalPort();
        Thread t = new Thread(this::acceptLoop, "fake-smtp");
        t.setDaemon(true);
        t.start();
        accepting = t;
        return port;
    }

    int port() {
        return port;
    }

    void mode(AfterData mode) {
        this.mode = mode;
    }

    /** Slice E (SEC-5): a slow but working server: waits this long before the 250 of an accepted message (0 = at once). */
    void acceptDelay(long millis) {
        this.acceptDelayMillis = millis;
    }

    /** Messages whose data was received completely (whatever the answer was). */
    int dataReceived() {
        return dataReceived.get();
    }

    /** Messages the server said yes to. */
    int accepted() {
        return accepted.get();
    }

    void stop() throws IOException {
        ServerSocket s = server;
        if (s != null) {
            s.close();
            try {
                accepting.join(5_000); // on Linux a thread inside accept() keeps the port until it wakes up, and the next start() would find it in use
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
        for (Socket c : open) {
            c.close();
        }
        open.clear();
    }

    private void acceptLoop() {
        ServerSocket s = server;
        while (!s.isClosed()) {
            try {
                Socket c = s.accept();
                open.add(c);
                Thread t = new Thread(() -> serve(c), "fake-smtp-client");
                t.setDaemon(true);
                t.start();
            } catch (IOException e) {
                return;
            }
        }
    }

    private void serve(Socket c) {
        try (c; BufferedReader in = new BufferedReader(new InputStreamReader(c.getInputStream(), StandardCharsets.UTF_8)); OutputStream out = c.getOutputStream()) {
            reply(out, "220 fake ESMTP");
            String line;
            while ((line = in.readLine()) != null) {
                String cmd = line.toUpperCase();
                if (cmd.startsWith("EHLO") || cmd.startsWith("HELO")) {
                    reply(out, "250-fake");
                    reply(out, "250 8BITMIME");
                } else if (cmd.startsWith("MAIL FROM") || cmd.startsWith("RCPT TO") || cmd.startsWith("RSET")) {
                    reply(out, "250 ok");
                } else if (cmd.startsWith("DATA")) {
                    reply(out, "354 go on");
                    while ((line = in.readLine()) != null && !line.equals(".")) {
                        // the message data
                    }
                    dataReceived.incrementAndGet();
                    switch (mode) {
                        case SILENT -> {
                            Thread.sleep(30_000);
                            return;
                        }
                        case BUSY -> reply(out, "451 try again later");
                        case ACCEPT -> {
                            if (acceptDelayMillis > 0) {
                                Thread.sleep(acceptDelayMillis);
                            }
                            accepted.incrementAndGet();
                            reply(out, "250 queued");
                        }
                    }
                } else if (cmd.startsWith("QUIT")) {
                    reply(out, "221 bye");
                    return;
                } else {
                    reply(out, "250 ok");
                }
            }
        } catch (IOException | InterruptedException e) {
            // the client went away
        }
    }

    private static void reply(OutputStream out, String text) throws IOException {
        out.write((text + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.flush();
    }
}
