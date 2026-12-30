package com.hsp.common.testsupport.probe;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.async.WebAsyncTask;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

/**
 * Test classpath only: answers that another thread writes after the request thread is free again (B-107, B-120). HSP has none today; the place of a caller must be
 * right for them too. Not under {@code _test}, which has a filter chain of its own. {@code kind} "photos" makes the address one of a stored file for {@code CallerPlacesFilter}, any other word an ordinary one.
 */
@RestController
@RequestMapping("/api/v1/_probe/async/{kind}")
public class StreamProbeController {

    public static volatile CountDownLatch go = new CountDownLatch(1);

    /** The first bytes at once, the end when the test says so. */
    @GetMapping("/stream")
    public ResponseEntity<StreamingResponseBody> stream(@PathVariable String kind) {
        CountDownLatch end = go;
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(out -> {
            out.write(new byte[100]);
            out.flush();
            await(end);
            out.write(new byte[100]);
        });
    }

    /** Writes until the caller is gone. */
    @GetMapping("/endless")
    public ResponseEntity<StreamingResponseBody> endless(@PathVariable String kind) {
        return ResponseEntity.ok().contentType(MediaType.APPLICATION_OCTET_STREAM).body(out -> {
            while (true) {
                out.write(new byte[64 * 1024]);
                out.flush();
            }
        });
    }

    /** Two rounds of the server: the work, then the answer. */
    @GetMapping("/later")
    public Callable<String> later(@PathVariable String kind) {
        CountDownLatch end = go;
        return () -> {
            await(end);
            return "later";
        };
    }

    /** On the thread of the request. */
    @GetMapping("/fails")
    public String fails(@PathVariable String kind) {
        throw new IllegalStateException("fails by the test");
    }

    @GetMapping("/broken")
    public Callable<String> broken(@PathVariable String kind) {
        return () -> {
            throw new IllegalStateException("broken by the test");
        };
    }

    @GetMapping("/timeout")
    public WebAsyncTask<String> timeout(@PathVariable String kind) {
        CountDownLatch never = new CountDownLatch(1);
        return new WebAsyncTask<>(200, () -> {
            never.await(2, TimeUnit.SECONDS);
            return "too late";
        });
    }

    private static void await(CountDownLatch end) {
        try {
            end.await(1, TimeUnit.MINUTES);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
