package com.hsp.auth.service;

import jakarta.annotation.PreDestroy;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Runs the sending of a code after the commit on another thread, so the answer and its time do not depend on whether
 * the number is known (BR-7). {@code hsp.auth.async-send=false} runs it on the calling thread, which tests use. It is
 * a class of its own, not a {@code TaskExecutor} bean, so Spring Boot keeps its own executor.
 */
@Component
public class LoginCodeDispatcher {

    private final ThreadPoolExecutor pool;

    public LoginCodeDispatcher(@Value("${hsp.auth.async-send:true}") boolean async) {
        // when the queue is full the code is dropped, not sent on the request thread (the person can ask again)
        this.pool = async ? new ThreadPoolExecutor(2, 8, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(200),
                runnable -> {
                    Thread t = new Thread(runnable, "login-code-sender");
                    t.setDaemon(true);
                    return t;
                }, new ThreadPoolExecutor.DiscardPolicy()) : null;
    }

    public void dispatch(Runnable task) {
        if (pool == null) {
            task.run();
        } else {
            pool.execute(task);
        }
    }

    @PreDestroy
    void stop() {
        if (pool != null) {
            pool.shutdown();
        }
    }
}
