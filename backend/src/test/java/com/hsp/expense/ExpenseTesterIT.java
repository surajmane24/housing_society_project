package com.hsp.expense;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.hsp.common.security.Role;
import com.hsp.common.storage.internal.FilePurgeJob;
import com.hsp.common.testsupport.MutableClock;
import com.hsp.common.testsupport.TestLogin.LoggedIn;
import com.hsp.common.testsupport.TestPhotos;
import com.hsp.common.testsupport.TestStorage;
import com.hsp.notification.NotificationTestSupport;
import com.hsp.people.entity.MemberStatus;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** F-007, tester: written from the requirements, through the endpoints only. What the tests of the developer do not cover. */
class ExpenseTesterIT extends ExpenseApiSupport {

    private static final String NEEDED = "EXPENSE_APPROVAL_NEEDED";
    private static final String DECIDED = "EXPENSE_DECIDED";
    private static final String EMOJI = "\uD83C\uDF89";
    private static final String NBSP = "\u00A0";

    @Autowired MutableClock time;
    @Autowired NotificationTestSupport nts;
    @Autowired FilePurgeJob purge;

    @AfterEach
    void backToToday() {
        time.reset();
    }

    private void setting(LoggedIn admin, boolean on) throws Exception {
        Number version = read(fetch(admin, SETTINGS), "$.version");
        saveSetting(admin, on, version == null ? null : version.longValue()).andExpect(status().isOk());
    }

    private List<String> told(LoggedIn who, String type) {
        return nts.inboxOf(who.member().getId()).stream().filter(i -> type.equals(i.get("type"))).map(i -> (String) i.get("body")).toList();
    }

    // ---- money, status, Sender and messages: a model of the requirements against the application ----

    private static final class Modelled {
        String id;
        String status;
        int sender = -1;
        long version;
        long paise;
        String category;
        LocalDate date;

        boolean counted() {
            return status.equals("RECORDED") || status.equals("APPROVED");
        }
    }

    private static String rupees(long paise) {
        return paise / 100 + "." + (paise % 100 < 10 ? "0" : "") + paise % 100;
    }

    /**
     * BR-4, BR-5, BR-11, AC-4.2, 4.3, 5.4, 5.5, 6.1 to 6.7, 7.5, 7.8, 8.1, 8.2, 8.5: 260 steps by three people in a random order. The expected status,
     * Sender, sums (whole paise) and messages come from a model written from the requirements, never from the code under test.
     */
    @Test
    void aRandomHistoryFollowsTheRequirements() throws Exception {
        LoggedIn first = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        LoggedIn[] people = {first, colleague(first, "Bela Two", Role.TREASURER), colleague(first, "Chetan Three", Role.SOCIETY_ADMIN, Role.TREASURER)};
        LoggedIn member = colleague(first, "Mina Member", Role.COMMITTEE_MEMBER, Role.OWNER);
        String[] categories = {"WATER", "LIFT", "OTHER"};
        Random random = new Random(7007);
        List<Modelled> all = new ArrayList<>();
        boolean on = false;
        int[] needed = new int[3];
        int[] decided = new int[3];
        for (int step = 0; step < 260; step++) {
            int who = random.nextInt(3);
            int action = all.size() < 5 ? 0 : random.nextInt(12);
            String at = "step " + step + " action " + action;
            if (action == 1) {
                on = !on;
                setting(people[who == 1 ? 0 : who], on);
                continue;
            }
            long paise = random.nextInt(4) == 0 ? 1 + random.nextInt(30) : 1 + random.nextInt(2_000_000_000);
            String category = categories[random.nextInt(3)];
            LocalDate date = today().minusDays(random.nextInt(90));
            Object[] values = {"amount", rupees(paise), "category", category, "expenseDate", date.toString()};
            if (action <= 3) {
                Modelled m = new Modelled();
                m.id = expense(people[who], values);
                m.status = on ? "WAITING_APPROVAL" : "RECORDED";
                m.sender = on ? who : -1;
                m.paise = paise;
                m.category = category;
                m.date = date;
                all.add(m);
                if (on) {
                    for (int p = 0; p < 3; p++) needed[p] += p == who ? 0 : 1;
                }
            } else {
                Modelled m = all.get(random.nextInt(all.size()));
                ResultActions answer;
                boolean allowed;
                if (action <= 6) {
                    answer = change(people[who], m.id, m.version, values);
                    allowed = m.status.equals("RECORDED") || (m.status.equals("WAITING_APPROVAL") || m.status.equals("REJECTED")) && m.sender == who;
                    if (allowed) {
                        boolean sent = on && !m.status.equals("WAITING_APPROVAL");
                        m.status = on ? "WAITING_APPROVAL" : "RECORDED";
                        if (sent) {
                            m.sender = who;
                            for (int p = 0; p < 3; p++) needed[p] += p == who ? 0 : 1;
                        }
                        m.paise = paise;
                        m.category = category;
                        m.date = date;
                    }
                } else if (action == 7) {
                    answer = cancel(people[who], m.id, m.version, "typed twice");
                    allowed = !m.status.equals("CANCELLED");
                    if (allowed) m.status = "CANCELLED";
                } else {
                    boolean approve = action <= 9;
                    answer = approve ? approve(people[who], m.id, m.version) : reject(people[who], m.id, m.version, "no bill attached");
                    allowed = m.status.equals("WAITING_APPROVAL") && m.sender != who;
                    if (allowed) {
                        m.status = approve ? "APPROVED" : "REJECTED";
                        decided[m.sender]++;
                    }
                }
                answer.andExpect(status().is(allowed ? 200 : 409));
                if (allowed) m.version++;
                Map<String, Object> row = row(m.id);
                assertThat(row.get("status")).as(at).isEqualTo(m.status);
                assertThat(row.get("version")).as(at).isEqualTo(m.version);
                if (m.status.equals("WAITING_APPROVAL")) assertThat(row.get("sender_member_id")).as(at).isEqualTo(people[m.sender].member().getId());
            }
            nts.process(first.society().getId());
            if (step % 20 == 0 || step == 259) compare(people[who], all, categories);
        }
        assertThat(all.stream().map(m -> m.status).distinct()).as("the history reached every status").hasSize(5);
        for (int p = 0; p < 3; p++) {
            assertThat(told(people[p], NEEDED)).as("waiting, person %d", p).hasSize(needed[p]);
            assertThat(told(people[p], DECIDED)).as("decided, person %d", p).hasSize(decided[p]);
            int mine = p;
            fetch(people[p], API).andExpect(jsonPath("$.waitingForMe").value((int) all.stream().filter(m -> m.status.equals("WAITING_APPROVAL") && m.sender != mine).count()));
        }
        assertThat(nts.inboxOf(member.member().getId())).isEmpty();
    }

    private void compare(LoggedIn who, List<Modelled> all, String[] categories) throws Exception {
        for (YearMonth month = YearMonth.from(today().minusDays(89)); !month.isAfter(YearMonth.from(today())); month = month.plusMonths(1)) {
            YearMonth m = month;
            List<Modelled> counted = all.stream().filter(x -> x.counted() && YearMonth.from(x.date).equals(m)).toList();
            ResultActions summary = fetch(who, "/api/v1/expense-summary?month=" + m).andExpect(status().isOk())
                    .andExpect(jsonPath("$.total.count").value(counted.size())).andExpect(jsonPath("$.total.amount").value(rupees(counted.stream().mapToLong(x -> x.paise).sum())));
            List<Modelled> waiting = all.stream().filter(x -> x.status.equals("WAITING_APPROVAL") && YearMonth.from(x.date).equals(m)).toList();
            summary.andExpect(jsonPath("$.waiting.count").value(waiting.size())).andExpect(jsonPath("$.waiting.amount").value(rupees(waiting.stream().mapToLong(x -> x.paise).sum())));
            int april = m.getMonthValue() >= 4 ? m.getYear() : m.getYear() - 1;
            long year = all.stream().filter(x -> x.counted() && !x.date.isBefore(LocalDate.of(april, 4, 1)) && !x.date.isAfter(LocalDate.of(april + 1, 3, 31))).mapToLong(x -> x.paise).sum();
            summary.andExpect(jsonPath("$.financialYear.total").value(rupees(year)));
            for (String c : categories) {
                long sum = counted.stream().filter(x -> x.category.equals(c)).mapToLong(x -> x.paise).sum();
                List<String> amounts = read(summary, "$.rows[?(@.category=='" + c + "')].amount");
                assertThat(amounts).as("%s %s", m, c).isEqualTo(sum == 0 ? List.of() : List.of(rupees(sum)));
                fetch(who, API + "?month=" + m + "&category=" + c + "&status=RECORDED&status=APPROVED").andExpect(jsonPath("$.countedTotal").value(rupees(sum)));
            }
        }
        fetch(who, API).andExpect(jsonPath("$.totalItems").value(all.size())).andExpect(jsonPath("$.countedTotal").value(rupees(all.stream().filter(Modelled::counted).mapToLong(x -> x.paise).sum())));
    }

    // ---- two (here four) people at once ----

    /** AC-4.7, 6.4, 6.5: approve, reject, cancel and a change by the Sender at one moment: one wins, one audit row, at most one message, nothing mixed. */
    @Test
    void fourPeopleAtOnce() throws Exception {
        LoggedIn sender = colleague(treasurer(), "Asha Patil", Role.TREASURER);
        LoggedIn a = colleague(sender, "Ravi Kale", Role.SOCIETY_ADMIN);
        LoggedIn b = colleague(sender, "Uma Rao", Role.TREASURER);
        LoggedIn c = colleague(sender, "Dev Nair", Role.SOCIETY_ADMIN);
        setting(a, true);
        int decisions = 0;
        for (int round = 1; round <= 12; round++) {
            String id = expense(sender, "amount", "10.00");
            List<Callable<ResultActions>> calls = List.of(() -> approve(a, id, 0), () -> reject(b, id, 0, "no bill attached"), () -> cancel(c, id, 0, "typed twice"),
                    () -> change(sender, id, 0, "amount", "99.00"));
            List<Integer> out = atOnce(calls);
            assertThat(out).as("round %d", round).containsOnlyOnce(200).allMatch(s -> s == 200 || s == 409);
            int winner = out.indexOf(200);
            decisions += winner < 2 ? 1 : 0;
            assertThat(row(id)).as("round %d", round).containsEntry("status", List.of("APPROVED", "REJECTED", "CANCELLED", "WAITING_APPROVAL").get(winner)).containsEntry("version", 1L)
                    .containsEntry("amount", new BigDecimal(winner == 3 ? "99.00" : "10.00"));
            assertThat(audit(sender)).filteredOn(r -> id.equals(r.get("target_id"))).hasSize(2);
        }
        nts.process(sender.society().getId());
        assertThat(told(sender, DECIDED)).hasSize(decisions);
    }

    private static List<Integer> atOnce(List<Callable<ResultActions>> calls) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(calls.size())) {
            CountDownLatch go = new CountDownLatch(1);
            List<Future<Integer>> started = calls.stream().map(c -> pool.submit(() -> {
                go.await();
                return c.call().andReturn().getResponse().getStatus();
            })).toList();
            go.countDown();
            List<Integer> out = new ArrayList<>();
            for (Future<Integer> f : started) out.add(f.get());
            return out;
        }
    }

    /** AC-1.7: one form key with two different contents at the same moment: one expense, the other person's content is refused. */
    @Test
    void oneKeyWithTwoContentsAtOnce() throws Exception {
        LoggedIn a = treasurer();
        for (int round = 1; round <= 10; round++) {
            String key = UUID.randomUUID().toString();
            assertThat(atOnce(List.of(() -> create(a, key, form("amount", "1.00")), () -> create(a, key, form("amount", "2.00"))))).as("round %d", round).containsExactlyInAnyOrder(201, 409);
            assertThat(count("expense", a)).isEqualTo(round);
        }
        // the same amount written in another way is the same form
        String key = UUID.randomUUID().toString();
        create(a, key, form("amount", "12500", "vendor", " Sharma Electricals ")).andExpect(status().isCreated());
        create(a, key.toUpperCase(), form("amount", "12500.00")).andExpect(status().isOk());
    }

    // ---- BR-4 and the version that was seen ----

    /** AC-6.4, E-4: the page of the first submission is worth nothing after a rejection and a correction. */
    @Test
    void aPageFromBeforeTheRejectionCannotApproveTheCorrection() throws Exception {
        LoggedIn sender = colleague(treasurer(), "Asha Patil", Role.TREASURER);
        LoggedIn a = colleague(sender, "Ravi Kale", Role.SOCIETY_ADMIN);
        LoggedIn b = colleague(sender, "Uma Rao", Role.TREASURER);
        setting(a, true);
        String id = expense(sender, "amount", "10.00");
        reject(a, id, 0, "no bill attached").andExpect(status().isOk());
        change(sender, id, 1, "amount", "9000.00").andExpect(status().isOk());
        for (long old : new long[] {0, 1}) {
            refused(approve(b, id, old), 409, "CONCURRENT_MODIFICATION");
            refused(reject(b, id, old, "no bill attached"), 409, "CONCURRENT_MODIFICATION");
        }
        approve(b, id, 2).andExpect(status().isOk()).andExpect(jsonPath("$.amount").value("9000.00")).andExpect(jsonPath("$.rejectedBy").value("Ravi Kale"));
    }

    /** BR-4, AC-8.2: who entered it and who sent it are two people: the decision is told to the Sender, not to the first one. */
    @Test
    void theDecisionIsToldToTheOneWhoSentIt() throws Exception {
        LoggedIn first = colleague(treasurer(), "Asha Patil", Role.TREASURER);
        LoggedIn sender = colleague(first, "Ravi Kale", Role.SOCIETY_ADMIN);
        LoggedIn third = colleague(first, "Uma Rao", Role.TREASURER);
        LoggedIn invited = new LoggedIn(first.society(), null, login.member(first.society(), com.hsp.common.testsupport.TestLogin.randomMobile(), "Ina Invited", java.util.Set.of(Role.SOCIETY_ADMIN),
                MemberStatus.INVITED), null, null);
        String id = expense(first);
        setting(sender, true);
        change(sender, id, 0, "amount", "77.00").andExpect(status().isOk());
        refused(change(first, id, 1), 409, "EXPENSE_SENDER_ONLY").andExpect(jsonPath("$.senderName").value("Ravi Kale"));
        nts.process(first.society().getId());
        assertThat(told(first, NEEDED)).hasSize(1);
        assertThat(told(third, NEEDED)).hasSize(1);
        assertThat(told(sender, NEEDED)).isEmpty();
        assertThat(nts.inboxOf(invited.member().getId())).as("not Active yet").isEmpty();
        approve(first, id, 1).andExpect(status().isOk());
        nts.process(first.society().getId());
        assertThat(told(sender, DECIDED)).hasSize(1);
        assertThat(told(first, DECIDED)).isEmpty();
        assertThat(told(third, DECIDED)).isEmpty();
    }

    // ---- texts ----

    /** AC-1.4, lesson B-050: characters, not UTF-16 units, at every limit; what is accepted comes back as typed and is never an error of the database. */
    @Test
    void lengthsAreCharactersAlsoWithEmoji() throws Exception {
        LoggedIn a = treasurer();
        create(a, form("vendor", "a" + EMOJI, "description", EMOJI, "billNumber", EMOJI, "paymentReference", EMOJI)).andExpect(status().isCreated()).andExpect(jsonPath("$.vendor").value("a" + EMOJI));
        invalid(create(a, form("vendor", EMOJI + "a")), "vendor");
        invalid(create(a, form("vendor", " a ")), "vendor");
        create(a, form("vendor", " a" + EMOJI.repeat(99) + " ", "description", EMOJI.repeat(200), "billNumber", EMOJI.repeat(30), "paymentReference", EMOJI.repeat(35)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.description").value(EMOJI.repeat(200)));
        invalid(create(a, form("vendor", "a" + EMOJI.repeat(100), "description", EMOJI.repeat(201), "billNumber", EMOJI.repeat(31), "paymentReference", EMOJI.repeat(36))), "vendor", "description",
                "billNumber", "paymentReference");
        // a half emoji is no character: a field error, never a 500
        for (String field : new String[] {"vendor", "description", "billNumber", "paymentReference"}) {
            String json = body(form(field, "abcHALF")).replace("HALF", "\\ud83d");
            invalid(send(a, post(API).header("Idempotency-Key", UUID.randomUUID().toString()).contentType(MediaType.APPLICATION_JSON).content(json)), field);
        }
        send(a, get(API).param("search", EMOJI.repeat(2))).andExpect(status().isOk()).andExpect(jsonPath("$.totalItems").value(1));
        String id = expense(a);
        invalid(cancel(a, id, 0, EMOJI.repeat(4)), "reason");
        invalid(cancel(a, id, 0, " \u3000 x \u2003 "), "reason");
        cancel(a, id, 0, " " + EMOJI.repeat(5) + " ").andExpect(status().isOk()).andExpect(jsonPath("$.cancelReason").value(EMOJI.repeat(5)));
    }

    /** B-055, B-057 (F-007 AC-4.5, 6.3): what cannot be seen at the ends is no part of a reason, at the cancel and at the rejection; the rest is stored. */
    @Test
    void aReasonPaddedWithNoBreakSpaces_refused() throws Exception {
        LoggedIn sender = treasurer();
        LoggedIn admin = colleague(sender, "Ravi Kale", Role.SOCIETY_ADMIN);
        setting(admin, true);
        String id = expense(sender);
        for (String reason : List.of("x" + NBSP.repeat(4), "    x", NBSP.repeat(5), "x\u200b\u200b\u200b\u200b", "\u2003four\u3000", "\u200b\ufeff\u2060\u200c\u200d")) {
            invalid(reject(admin, id, 0, reason), "reason");
            invalid(cancel(admin, id, 0, reason), "reason");
        }
        reject(admin, id, 0, NBSP + "no bill attached\u3000").andExpect(status().isOk()).andExpect(jsonPath("$.rejectReason").value("no bill attached"));
        cancel(admin, expense(sender), 0, "\u200bदोनदा नोंदवले" + NBSP).andExpect(status().isOk()).andExpect(jsonPath("$.cancelReason").value("दोनदा नोंदवले"));
    }

    // ---- dates ----

    /** AC-1.6, 7.1: half past midnight in India is still the day before in UTC. */
    @Test
    void aroundMidnightInIndia() throws Exception {
        time.setToday(LocalDate.of(2027, 1, 1));
        time.advance(Duration.ofMinutes(-(11 * 60 + 30))); // 00:30 on 01-Jan-2027
        LoggedIn a = treasurer();
        expense(a, "expenseDate", "2027-01-01", "amount", "5.00");
        invalid(create(a, form("expenseDate", "2027-01-02")), "expenseDate");
        expense(a, "expenseDate", "2026-01-01", "amount", "6.00"); // 365 days
        invalid(create(a, form("expenseDate", "2025-12-31")), "expenseDate");
        fetch(a, "/api/v1/expense-summary").andExpect(jsonPath("$.month").value("2027-01")).andExpect(jsonPath("$.total.amount").value("5.00"));
        time.advance(Duration.ofMinutes(-31)); // 23:59 on 31-Dec-2026
        LoggedIn b = treasurer();
        invalid(create(b, form("expenseDate", "2027-01-01")), "expenseDate");
        expense(b, "expenseDate", "2026-12-31");
        fetch(b, "/api/v1/expense-summary").andExpect(jsonPath("$.month").value("2026-12"));
    }

    // ---- files ----

    private static byte[] join(byte[]... parts) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (byte[] p : parts) out.writeBytes(p);
        return out.toByteArray();
    }

    private static byte[] latin(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    /** AC-2.2: more kinds with a wrong name than the developer tried, and cut-off pictures. */
    @Test
    void moreFilesThatAreNotWhatTheySay() throws Exception {
        LoggedIn a = treasurer();
        byte[] jpeg = TestPhotos.jpeg(60, 40);
        Map<String, byte[]> wrong = Map.of("heic", latin("\0\0\0\u0018ftypheic\0\0\0\0mif1heic"), "webp", latin("RIFF\u0024\0\0\0WEBPVP8 "), "bmp", join(latin("BM"), new byte[60]), "tiff",
                latin("II*\0\b\0\0\0\0\0"), "zip", latin("PK\u0003\u0004") , "pdf without an end", latin("%PDF-1.7\n1 0 obj"), "pdf not at the start", join(latin("\n"), TestPhotos.pdf("x")), "html then pdf",
                join(latin("<html>"), TestPhotos.pdf("x")), "only a jpeg mark", latin("\u00ff\u00d8\u00ff"), "half a png", Arrays.copyOf(TestPhotos.png(200, 200), 60));
        for (var w : wrong.entrySet()) {
            assertThat(upload(a, "bill.jpg", "image/jpeg", w.getValue()).andReturn().getResponse().getStatus()).as(w.getKey()).isEqualTo(422);
        }
        refused(upload(a, "bill.jpg", "image/jpeg", Arrays.copyOf(jpeg, jpeg.length / 2)), 422, "FILE_REFUSED").andExpect(jsonPath("$.reason").value("UNREADABLE"));
        assertThat(count("stored_file", a)).isZero();
        // exactly 5 MB is allowed, one byte more is not
        byte[] end = latin("\n%%EOF\n");
        byte[] exact = join(latin("%PDF-1.4\n"), new byte[5 * 1024 * 1024 - 9 - end.length], end);
        assertThat(exact).hasSize(5 * 1024 * 1024);
        upload(a, "a.pdf", "application/pdf", exact).andExpect(status().isCreated()).andExpect(jsonPath("$.sizeBytes").value(5 * 1024 * 1024));
        refused(upload(a, "a.pdf", "application/pdf", join(latin("%PDF-1.4\n"), new byte[1], Arrays.copyOfRange(exact, 9, exact.length))), 413, "FILE_TOO_LARGE");
    }

    /** AC-2.4: nothing behind the end of the picture, no text chunk and no thumbnail survives, in the storage itself and not only in the download. */
    @Test
    void whatIsStoredHasNothingButThePicture() throws Exception {
        LoggedIn a = treasurer();
        byte[] photo = join(TestPhotos.phoneJpeg(TestPhotos.picture(200, 100, BufferedImage.TYPE_INT_RGB), 8), latin("PK\u0003\u0004hidden archive"), TestPhotos.jpeg(16, 12));
        byte[] png = TestPhotos.pngWithText(TestPhotos.png(50, 40));
        String one = read(upload(a, "a.jpg", "image/jpeg", photo).andExpect(status().isCreated()).andExpect(jsonPath("$.width").value(100)).andExpect(jsonPath("$.height").value(200)), "$.id");
        String two = read(upload(a, "a.png", "image/png", png).andExpect(status().isCreated()), "$.id");
        String id = expense(a, "fileIds", List.of(one, two));
        List<byte[]> objects = stored(a);
        assertThat(objects).hasSize(2);
        for (byte[] bytes : Stream.concat(objects.stream(), Stream.of(download(a, id, one).andReturn().getResponse().getContentAsByteArray(), download(a, id, two).andReturn().getResponse()
                .getContentAsByteArray())).toList()) {
            assertThat(new String(bytes, StandardCharsets.ISO_8859_1)).doesNotContain(TestPhotos.GPS, TestPhotos.CAMERA, TestPhotos.COMMENT, "Exif", "eXIf", "tEXt", "hidden archive", "PK\u0003\u0004");
            assertThat(ImageIO.read(new ByteArrayInputStream(bytes))).isNotNull();
        }
    }

    private List<byte[]> stored(LoggedIn of) {
        var s3 = TestStorage.client();
        return s3.listObjectsV2(r -> r.bucket(TestStorage.BUCKET)).contents().stream().filter(o -> o.key().contains(of.society().getId().toString()))
                .map(o -> s3.getObjectAsBytes(r -> r.bucket(TestStorage.BUCKET).key(o.key())).asByteArray()).toList();
    }

    /** AC-2.10, 4.3: the Sender takes a file away from a rejected expense: nobody opens it from now on, and the job really deletes the bytes. */
    @Test
    void aFileTakenAwayIsReallyDeleted() throws Exception {
        LoggedIn sender = treasurer();
        LoggedIn admin = colleague(sender, "Ravi Kale", Role.SOCIETY_ADMIN);
        setting(admin, true);
        String wrong = pdf(sender);
        String right = pdf(sender);
        String id = expense(sender, "fileIds", List.of(wrong, right));
        reject(admin, id, 0, "wrong photo attached").andExpect(status().isOk());
        // the other person cannot take it away
        refused(change(admin, id, 1, "fileIds", List.of(right)), 409, "EXPENSE_SENDER_ONLY");
        assertThat(fileStatus(wrong)).isEqualTo("ATTACHED");
        change(sender, id, 1, "fileIds", List.of(right)).andExpect(status().isOk());
        for (LoggedIn who : List.of(sender, admin)) refused(download(who, id, wrong), 404, "FILE_NOT_FOUND");
        assertThat(stored(sender)).hasSize(2);
        purge.runOnce();
        assertThat(fileStatus(wrong)).isEqualTo("PURGED");
        assertThat(stored(sender)).hasSize(1);
        download(admin, id, right).andExpect(status().isOk());
    }

    /** AC-2.1, 4.1: a colleague keeps the files he did not upload and adds one of his own; six are refused and change nothing. */
    @Test
    void aColleagueKeepsTheFilesAndAddsOne() throws Exception {
        LoggedIn a = treasurer();
        LoggedIn b = colleague(a, "Ravi Kale", Role.SOCIETY_ADMIN);
        List<String> files = new ArrayList<>(List.of(pdf(a), pdf(a), pdf(a), pdf(a)));
        String id = expense(a, "fileIds", files);
        files.add(pdf(b));
        change(b, id, 0, "fileIds", files).andExpect(status().isOk()).andExpect(jsonPath("$.files.length()").value(5));
        files.add(pdf(b));
        invalid(change(b, id, 1, "fileIds", files), "fileIds");
        assertThat(row(id)).containsEntry("version", 1L);
        fetch(a, API).andExpect(jsonPath("$.items[0].fileCount").value(5));
    }

    // ---- who sees nothing ----

    /** AC-2.7, 9.2, 9.4: another society's Admin and every other role, on an expense that exists, through every address. */
    @Test
    void nobodyElseSeesAnything() throws Exception {
        LoggedIn a = treasurer();
        String file = pdf(a);
        String id = expense(a, "vendor", "Onlyours Ltd", "fileIds", List.of(file));
        for (Role role : new Role[] {Role.COMMITTEE_MEMBER, Role.OWNER, Role.TENANT, Role.FAMILY_MEMBER}) {
            LoggedIn who = colleague(a, "Some Body", role);
            for (String path : new String[] {API, API + "/" + id, API + "/" + id + "/files/" + file, "/api/v1/expense-summary", SETTINGS}) {
                String body = refused(fetch(who, path), 403, "FORBIDDEN").andReturn().getResponse().getContentAsString();
                assertThat(body).doesNotContain("Onlyours");
            }
        }
        LoggedIn other = login.active(java.util.Set.of(Role.SOCIETY_ADMIN));
        refused(fetch(other, API + "/" + id), 404, "NOT_FOUND");
        refused(download(other, id, file), 404, "NOT_FOUND");
        refused(change(other, id, 0), 404, "NOT_FOUND");
        refused(cancel(other, id, 0, "typed twice"), 404, "NOT_FOUND");
        String own = expense(other, "amount", "1.00");
        refused(download(other, own, file), 404, "FILE_NOT_FOUND");
        refused(change(other, own, 0, "fileIds", List.of(file)), 404, "FILE_NOT_FOUND");
        fetch(other, API + "?search=Onlyours").andExpect(jsonPath("$.totalItems").value(0));
        fetch(other, API).andExpect(jsonPath("$.countedTotal").value("1.00"));
        fetch(other, "/api/v1/expense-summary").andExpect(jsonPath("$.total.amount").value("1.00"));
        assertThat(row(id)).containsEntry("version", 0L);
        // there is no other way to change or remove an expense
        for (var request : List.of(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete(API + "/" + id), org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .patch(API + "/" + id).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"APPROVED\"}"))) {
            assertThat(send(a, request).andReturn().getResponse().getStatus()).isIn(403, 404, 405);
        }
        // fields nobody may set are ignored or refused, never taken
        Map<String, Object> sly = form("status", "APPROVED", "enteredBy", "Somebody", "senderMemberId", UUID.randomUUID().toString(), "version", 0);
        send(a, put(API + "/" + id).contentType(MediaType.APPLICATION_JSON).content(body(sly)));
        assertThat(row(id)).containsEntry("status", "RECORDED").containsEntry("sender_member_id", null);
    }
}
