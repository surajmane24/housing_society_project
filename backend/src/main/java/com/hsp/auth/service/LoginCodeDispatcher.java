package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.service.LoginCodeResolver.Pending;
import com.hsp.auth.service.LoginCodeSender.Outcome;
import com.hsp.auth.service.LoginCodeSender.Result;
import jakarta.annotation.PreDestroy;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * What happens to a login code after the request was answered (F-025 D-2, design 5.4), in two stages, both in memory only: <b>resolve</b>
 * ({@link LoginCodeResolver}) and <b>send</b> ({@link LoginCodeSender}). So the answer and its time do not depend on the number (BR-7, AC-4.3),
 * and a slow mail server keeps no look-up waiting.
 *
 * <ul>
 *   <li>A full queue drops the code; at most once a minute one line says how many were dropped (AC-3.6). The person can ask again.
 *   <li>A mail is tried at 0, 5 and 20 seconds, again only when the server certainly did not take it; each try is given up after 10 seconds, and
 *       a try that was given up may have been delivered, so it is the last one (AC-3.5). Then one line with the kind of error.
 *   <li>A stop of the server empties both queues; nothing is stored that could be sent later (AC-3.11).
 * </ul>
 * {@code hsp.auth.async-send=false} runs both stages on the calling thread, which tests use. It is a class of its own, not a
 * {@code TaskExecutor} bean, so Spring Boot keeps its own executor.
 */
@Component
public class LoginCodeDispatcher {

    static final int RESOLVE_THREADS = 2;
    static final int SEND_THREADS = 8;
    static final Duration DROP_LINE_PAUSE = Duration.ofMinutes(1);
    private static final Logger log = LoggerFactory.getLogger(LoginCodeDispatcher.class);

    private final LoginCodeResolver resolver;
    private final ObjectProvider<LoginCodeSender> sender;
    private final HspAuthProperties props;
    private final Clock clock;
    /** Null when both stages run on the calling thread. */
    private final ThreadPoolExecutor resolving;
    private final ThreadPoolExecutor sending;
    /** One thread per running try, so that a try can be given up; at most one per send thread and the tries that were given up. */
    private final ExecutorService calls = Executors.newCachedThreadPool(daemon("login-code-mail"));

    private final Object dropLock = new Object();
    private long dropped;
    private Instant lastDropLine;

    public LoginCodeDispatcher(LoginCodeResolver resolver, ObjectProvider<LoginCodeSender> sender, HspAuthProperties props, Clock clock,
            @Value("${hsp.auth.async-send:true}") boolean async) {
        this.resolver = resolver;
        this.sender = sender;
        this.props = props;
        this.clock = clock;
        this.resolving = async ? pool("login-code-resolver", RESOLVE_THREADS, props.resolveQueue()) : null;
        this.sending = async ? pool("login-code-sender", SEND_THREADS, props.sendQueue()) : null;
    }

    /** Takes over a code request that is stored and committed. Returns at once and never throws. */
    public void resolve(Pending pending) {
        run(resolving, () -> resolver.resolve(pending).ifPresent(mail -> run(sending, () -> send(mail))));
    }

    private void run(ThreadPoolExecutor pool, Runnable stage) {
        if (pool == null) {
            stage.run();
            return;
        }
        try {
            pool.execute(stage);
        } catch (RejectedExecutionException e) {
            if (!pool.isShutdown()) {
                drop();
            }
        }
    }

    private void drop() {
        long toReport;
        synchronized (dropLock) {
            dropped++;
            Instant now = clock.instant();
            // a line "in the future" (a test clock that jumped back) counts as none, as in WrongCodeWatch
            if (lastDropLine != null && !lastDropLine.isAfter(now) && Duration.between(lastDropLine, now).compareTo(DROP_LINE_PAUSE) < 0) {
                return;
            }
            lastDropLine = now;
            toReport = dropped;
            dropped = 0;
        }
        log.warn("{} login codes were not sent: the queue was full", toReport);
    }

    private void send(LoginCodeMail mail) {
        LoginCodeSender available = sender.getIfAvailable();
        if (available == null) {
            log.warn("A login code could not be sent (no sender)");
            return;
        }
        long start = System.nanoTime();
        Result result = null;
        try {
            for (Duration at : props.sendTries()) {
                long wait = at.toNanos() - (System.nanoTime() - start);
                if (wait > 0) {
                    TimeUnit.NANOSECONDS.sleep(wait);
                }
                result = tryOnce(available, mail);
                if (result.outcome() != Outcome.TEMPORARY) {
                    break;
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // the server stops
            return;
        } catch (RejectedExecutionException e) {
            return; // the server stops
        }
        if (result != null && result.outcome() != Outcome.ACCEPTED) {
            log.warn("A login code could not be sent ({})", result.kind());
        }
    }

    private Result tryOnce(LoginCodeSender available, LoginCodeMail mail) throws InterruptedException {
        Future<Result> call = calls.submit(() -> available.send(mail));
        try {
            return call.get(props.sendTryTimeout().toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            call.cancel(true);
            return new Result(Outcome.FAILED, "TIMEOUT");
        } catch (ExecutionException e) {
            // not expected (a sender answers with a Result); the class only, its text can hold the address
            return new Result(Outcome.FAILED, e.getCause().getClass().getSimpleName());
        }
    }

    /** Threads are made when they are needed, up to {@code threads}, before anything waits in the queue, and end after 30 idle seconds. */
    private static ThreadPoolExecutor pool(String name, int threads, int queue) {
        ThreadPoolExecutor pool = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(queue), daemon(name));
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    private static ThreadFactory daemon(String name) {
        return runnable -> {
            Thread t = new Thread(runnable, name);
            t.setDaemon(true);
            return t;
        };
    }

    @PreDestroy
    void stop() {
        if (resolving != null) {
            resolving.shutdownNow();
            sending.shutdownNow();
        }
        calls.shutdownNow();
    }
}
