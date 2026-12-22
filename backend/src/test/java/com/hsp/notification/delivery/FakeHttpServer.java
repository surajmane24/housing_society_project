package com.hsp.notification.delivery;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

/**
 * TEST ONLY: a local HTTP server on a random port that stands in for FCM, Google's token endpoint and APNs (design 13.2: providers
 * are tested against fake servers). Answers are scripted per path prefix (in order; the last one repeats); every request is kept.
 */
final class FakeHttpServer implements AutoCloseable {

    record Answer(int status, String body, long delayMillis, Map<String, String> headers) {
        static Answer of(int status, String body) {
            return new Answer(status, body, 0, Map.of());
        }

        Answer slow(long millis) {
            return new Answer(status, body, millis, headers);
        }
    }

    record Request(String method, String path, Map<String, List<String>> headers, String body) {
        String header(String name) {
            return headers.entrySet().stream().filter(e -> e.getKey().equalsIgnoreCase(name)).map(e -> e.getValue().get(0)).findFirst()
                    .orElse(null);
        }
    }

    private final HttpServer server;
    private final Map<String, Queue<Answer>> answers = new ConcurrentHashMap<>();
    private final Map<String, Answer> last = new ConcurrentHashMap<>();
    private final List<Request> requests = new CopyOnWriteArrayList<>();

    FakeHttpServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getRawPath();
            String body;
            try (InputStream in = exchange.getRequestBody()) {
                body = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            requests.add(new Request(exchange.getRequestMethod(), path, Map.copyOf(exchange.getRequestHeaders()), body));
            Answer a = next(path);
            if (a.delayMillis() > 0) {
                try {
                    Thread.sleep(a.delayMillis());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            a.headers().forEach((k, v) -> exchange.getResponseHeaders().add(k, v));
            byte[] bytes = a.body() == null ? new byte[0] : a.body().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            try {
                exchange.sendResponseHeaders(a.status(), bytes.length == 0 ? -1 : bytes.length);
                if (bytes.length > 0) {
                    try (OutputStream out = exchange.getResponseBody()) {
                        out.write(bytes);
                    }
                }
            } catch (IOException e) {
                // the client gave up (time-out test)
            } finally {
                exchange.close();
            }
        });
        server.start();
    }

    private Answer next(String path) {
        String key = answers.keySet().stream().filter(path::startsWith).max((a, b) -> a.length() - b.length()).orElse(null);
        if (key == null) {
            return Answer.of(404, "{}");
        }
        Answer a = answers.get(key).poll();
        if (a != null) {
            last.put(key, a);
            return a;
        }
        return last.getOrDefault(key, Answer.of(404, "{}"));
    }

    /** The next answers for paths that start with the prefix. */
    FakeHttpServer answer(String pathPrefix, Answer... next) {
        answers.computeIfAbsent(pathPrefix, k -> new ConcurrentLinkedQueue<>()).addAll(List.of(next));
        return this;
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    List<Request> requests() {
        return List.copyOf(requests);
    }

    List<Request> requests(String pathPrefix) {
        return requests.stream().filter(r -> r.path().startsWith(pathPrefix)).toList();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
