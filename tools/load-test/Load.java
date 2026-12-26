import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The load of HSP's memory test: 6 threads upload pictures without a pause to every upload address in turn, 200 threads read. All settings
 * come from environment variables (env.sh). An account has at most one upload at a time (the server allows no more), and every accepted file is
 * taken back at once, so the limit of 20 unattached files is never met. The result is 1 when more than 1 % of the uploads were refused with
 * 429: then the run measured refusals, not uploads, and needs more accounts.
 */
public class Load {

    private static final int UPLOADERS = 6;
    private static final int READERS = 200;
    private static final double MOST_TOO_MANY = 0.01;
    private static final String FORM = "multipart/form-data; boundary=XhspX";

    /** 20 uploads: 4 of 50 megapixels 4:2:0 and 4 of 25 megapixels 4:4:4 (both at the server's budget), 11 phone photos, 1 with 50 scans. */
    private static final String[] MIX = ("budget420 phone1 budget444 phone2 phone3 phone1 budget420 phone2 budget444 phone3 "
            + "scans50 phone1 budget420 phone2 budget444 phone3 phone1 budget420 budget444 phone2").split(" ");
    private static final String[] READ_COMMITTEE = {"/api/v1/me", "/api/v1/notices", "/api/v1/all-notices", "/api/v1/expenses", "/actuator/health",
        "/api/v1/me/inbox-items"};
    private static final String[] READ_RESIDENT = {"/api/v1/me", "/api/v1/notices", "/api/v1/my-complaints", "/api/v1/my-flats", "/actuator/health",
        "/api/v1/me/inbox-items"};

    private static final String API = setting("LOAD_API");
    private static final String MAIL = setting("LOAD_MAILPIT");
    private static final Map<String, AtomicLong> COUNT = new ConcurrentSkipListMap<>();
    private static volatile boolean stop;
    private static long start;

    record Answer(int code, String body) {}

    /** An upload address and the accounts that are free at this moment. */
    record Target(String name, String address, LinkedBlockingQueue<Account> free) {}

    public static void main(String[] args) throws Exception {
        System.setProperty("http.maxConnections", "400");
        long seconds = Long.parseLong(setting("LOAD_SECONDS"));
        long atLeast = Long.parseLong(setting("LOAD_MIN_ACCEPTED"));
        List<Account> accounts = new ArrayList<>();
        List<Target> targets = List.of(
                target("expense", "/api/v1/expense-files", "LOAD_ACCOUNTS_EXPENSES", READ_COMMITTEE, accounts),
                target("notice", "/api/v1/notice-files", "LOAD_ACCOUNTS_NOTICES", READ_COMMITTEE, accounts),
                target("complaint", "/api/v1/complaint-photos", "LOAD_ACCOUNTS_COMPLAINTS", READ_RESIDENT, accounts));
        Map<String, byte[]> pictures = new HashMap<>();
        for (String name : MIX) {
            pictures.put(name, form(Files.readAllBytes(Path.of("pics", name + ".jpg"))));
        }

        start = System.currentTimeMillis();
        System.out.println("START " + start / 1000 + " accounts " + accounts.size());
        for (int k = 0; k < UPLOADERS; k++) {
            int me = k;
            thread(() -> uploadUntilStopped(me, targets, pictures));
        }
        for (int k = 0; k < READERS; k++) {
            int me = k;
            thread(() -> readUntilStopped(me, accounts.get(me % accounts.size())));
        }

        long renew = start + 300_000;
        long line = start + 30_000;
        while (!Files.exists(Path.of("STOP"))) {
            long ran = System.currentTimeMillis() - start;
            if (ran >= seconds * 1000 && (accepted() >= atLeast || ran >= 3 * seconds * 1000)) {
                break;
            }
            Thread.sleep(1000);
            long now = System.currentTimeMillis();
            if (now > renew) { // an access token lives 10 minutes
                renew = now + 300_000;
                accounts.forEach(Account::renew);
            }
            if (now > line) {
                line = now + 30_000;
                System.out.println((now - start) / 1000 + "s " + COUNT);
                if (sum(k -> k.contains("Exception")) > 5000) {
                    System.out.println("server gone");
                    break;
                }
            }
        }
        stop = true;
        Thread.sleep(8000);
        report(targets);
    }

    private static void report(List<Target> targets) {
        long uploads = sum(k -> k.startsWith("UP "));
        long tooMany = sum(k -> k.startsWith("UP ") && k.contains(" 429"));
        System.out.println("END " + System.currentTimeMillis() / 1000 + " accepted pictures " + accepted());
        COUNT.forEach((k, v) -> System.out.println("  " + k + " = " + v));
        for (Target t : targets) {
            System.out.println("accepted at " + t.name + ": " + sum(k -> k.startsWith("UP ") && k.endsWith("_" + t.name + " 201")));
        }
        Map<String, Long> answers = new TreeMap<>(); // "201", "422 ...", "503 ...": the part behind the picture and the address
        COUNT.forEach((k, v) -> {
            if (k.startsWith("UP ")) {
                answers.merge(k.split(" ", 3)[2], v.get(), Long::sum);
            }
        });
        System.out.println("uploads by answer: " + answers);
        System.out.printf("answers 500: %d; uploads: %d, of them 429: %d (%.2f %%)%n", sum(k -> k.contains(" 500")), uploads, tooMany,
                uploads == 0 ? 0.0 : 100.0 * tooMany / uploads);
        boolean measuredUploads = uploads > 0 && tooMany <= MOST_TOO_MANY * uploads;
        System.out.println(measuredUploads ? "This run measured uploads." : "This run DOES NOT COUNT: no uploads, or too many of them were answered 429. Use more accounts.");
        System.exit(measuredUploads ? 0 : 1);
    }

    private static void uploadUntilStopped(int me, List<Target> targets, Map<String, byte[]> pictures) {
        for (int i = me * 3; !stop; i++) {
            String picture = MIX[i % MIX.length];
            // each picture goes to another address in the next round, whatever the number of addresses
            Target target = targets.get((i % MIX.length + i / MIX.length + me) % targets.size());
            String name = "UP " + picture + "_" + target.name + " ";
            Account account = null;
            try {
                account = target.free.take(); // the one that waited longest
                Answer a = call("POST", API + target.address, account.access, FORM, pictures.get(picture));
                String why = find("\"reason\":\"([^\"]+)\"", a.body);
                hit(name + a.code + (why == null ? "" : " " + why));
                if (a.code == 201) {
                    String id = find("\"id\":\"([^\"]+)\"", a.body);
                    hit("DISCARD " + call("DELETE", API + target.address + "/" + id, account.access, null, null).code);
                }
            } catch (Exception e) {
                hit(name + e.getClass().getSimpleName());
                nap(200);
            } finally {
                if (account != null) {
                    target.free.add(account);
                }
            }
        }
    }

    /** 10 seconds of every minute without a pause, else one request every 1 to 2.5 seconds. */
    private static void readUntilStopped(int me, Account account) {
        for (int i = me; !stop; i++) {
            try {
                hit("GET " + call("GET", API + account.read[i % account.read.length], account.access, null, null).code);
            } catch (Exception e) {
                hit("GET " + e.getClass().getSimpleName());
                nap(200);
            }
            if ((System.currentTimeMillis() - start) % 60_000 > 10_000) {
                nap(1000 + ThreadLocalRandom.current().nextInt(1500));
            }
        }
    }

    // ---- accounts

    private static Target target(String name, String address, String variable, String[] read, List<Account> all) throws Exception {
        LinkedBlockingQueue<Account> free = new LinkedBlockingQueue<>();
        for (String range : setting(variable).split(",")) {
            String[] ends = range.trim().split("-");
            for (long mobile = Long.parseLong(ends[0]); mobile <= Long.parseLong(ends[ends.length - 1]); mobile++) {
                Account account = new Account("+91" + mobile, read);
                account.login();
                free.add(account);
                all.add(account);
            }
        }
        return new Target(name, address, free);
    }

    /** Logs in as a person does: asks for a code and reads it in the mail catcher. */
    private static final class Account {

        private final String mobile;
        private final String[] read;
        private volatile String access;
        private String refresh;

        Account(String mobile, String[] read) {
            this.mobile = mobile;
            this.read = read;
        }

        void login() throws Exception {
            Answer asked = call("POST", API + "/api/v1/auth/otp", null, "application/json", json("mobile", mobile));
            String id = find("\"codeRequestId\":\"([^\"]+)\"", asked.body);
            if (id == null) {
                throw new IllegalStateException("No login code for " + mobile + ": " + asked + " (seed.sh makes the accounts; one code a minute)");
            }
            String code = null;
            for (int i = 0; i < 40 && code == null; i++) {
                Thread.sleep(300);
                String mail = call("GET", MAIL + "/api/v1/search?query=to:" + mobile.substring(1) + "@otp.hsp.local", null, null, null).body;
                code = find("\"Snippet\":\"[^\"]*?\\b(\\d{6})\\b", mail);
            }
            take(call("POST", API + "/api/v1/auth/login", null, "application/json",
                    json("codeRequestId", id, "mobile", mobile, "code", code, "client", "MOBILE")));
        }

        void renew() {
            try {
                take(call("POST", API + "/api/v1/auth/refresh", null, "application/json", json("refreshToken", refresh)));
            } catch (Exception e) {
                System.out.println("RENEW failed " + e);
            }
        }

        private void take(Answer a) {
            String newAccess = find("\"accessToken\":\"([^\"]+)\"", a.body);
            String newRefresh = find("\"refreshToken\":\"([^\"]+)\"", a.body);
            if (newAccess == null || newRefresh == null) {
                throw new IllegalStateException("login " + a.code);
            }
            access = newAccess;
            refresh = newRefresh;
        }
    }

    // ---- small helpers

    private static Answer call(String method, String url, String token, String type, byte[] body) throws IOException {
        HttpURLConnection c = (HttpURLConnection) URI.create(url).toURL().openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(20_000);
        c.setReadTimeout(90_000);
        if (token != null) {
            c.setRequestProperty("Authorization", "Bearer " + token);
        }
        if (body != null) {
            c.setRequestProperty("Content-Type", type);
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(body.length);
            try (OutputStream out = c.getOutputStream()) {
                out.write(body);
            }
        }
        int code = c.getResponseCode();
        try (InputStream in = code >= 400 ? c.getErrorStream() : c.getInputStream()) {
            return new Answer(code, in == null ? "" : new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    private static byte[] form(byte[] file) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.writeBytes("--XhspX\r\nContent-Disposition: form-data; name=\"file\"; filename=\"a.jpg\"\r\nContent-Type: image/jpeg\r\n\r\n".getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(file);
        out.writeBytes("\r\n--XhspX--\r\n".getBytes(StandardCharsets.US_ASCII));
        return out.toByteArray();
    }

    private static byte[] json(String... namesAndValues) {
        StringBuilder s = new StringBuilder("{");
        for (int i = 0; i < namesAndValues.length; i += 2) {
            s.append(i == 0 ? "" : ",").append('"').append(namesAndValues[i]).append("\":\"").append(namesAndValues[i + 1]).append('"');
        }
        return s.append('}').toString().getBytes(StandardCharsets.UTF_8);
    }

    private static String find(String pattern, String text) {
        Matcher m = Pattern.compile(pattern).matcher(text);
        return m.find() ? m.group(1) : null;
    }

    private static String setting(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " is not set (run.sh reads env.sh)");
        }
        return value.trim();
    }

    private static void thread(Runnable work) {
        Thread t = new Thread(work);
        t.setDaemon(true);
        t.start();
    }

    private static void hit(String what) {
        COUNT.computeIfAbsent(what, k -> new AtomicLong()).incrementAndGet();
    }

    private static long sum(Predicate<String> which) {
        return COUNT.entrySet().stream().filter(e -> which.test(e.getKey())).mapToLong(e -> e.getValue().get()).sum();
    }

    private static long accepted() {
        return sum(k -> k.startsWith("UP ") && k.endsWith(" 201"));
    }

    private static void nap(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
