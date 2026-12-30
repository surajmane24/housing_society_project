import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * B-004 (AC-B004.9, F-009 SEC-2): does a person still get his picture stored while others upload the heaviest pictures without a pause? Each scene has accounts of its
 * own, because a person may upload 60 files an hour. The person uploads a phone photo every 4 seconds and takes it back at once. The result is 1 when he was refused.
 */
public class HeavyPictures {

    private static final String PHOTOS = Load.API + "/api/v1/complaint-photos";
    private static long nextMobile;

    private record Upload(int code, long ms, long at) {}

    public static void main(String[] args) throws Exception {
        nextMobile = Long.parseLong(Load.setting("LOAD_ACCOUNTS_COMPLAINTS").split("-")[0]);
        long seconds = Long.parseLong(Load.setting("LOAD_SECONDS"));
        byte[] phone = Load.form(Files.readAllBytes(Path.of("pics", "phone1.jpg")));
        Load.Account alone = account();
        Map<String, byte[]> heavy = new TreeMap<>();
        for (String name : List.of("budget420", "budget444", "scans50")) {
            heavy.put(name, Load.form(Files.readAllBytes(Path.of("pics", name + ".jpg"))));
            System.out.println(name + " alone: " + upload(alone, heavy.get(name), 0));
        }
        int refused = scene("nobody else", 0, 0, null, phone, 60);
        for (String name : List.of("scans50", "budget420")) {
            refused += scene("two accounts, " + name + ", one at a time", 2, 1, heavy.get(name), phone, seconds);
            refused += scene("two accounts, " + name + ", 20 at a time", 2, 20, heavy.get(name), phone, seconds);
            refused += scene("three accounts, " + name + ", 20 at a time", 3, 20, heavy.get(name), phone, seconds);
        }
        System.out.println(refused == 0 ? "The other person was never refused." : "The other person was refused " + refused + " times.");
        System.exit(refused == 0 ? 0 : 1);
    }

    private static int scene(String name, int accounts, int threads, byte[] heavy, byte[] phone, long seconds) throws Exception {
        List<Load.Account> crowd = new ArrayList<>();
        for (int i = 0; i < accounts; i++) {
            crowd.add(account());
        }
        Load.Account person = account();
        List<Upload> theirs = Collections.synchronizedList(new ArrayList<>());
        List<Upload> his = new ArrayList<>();
        long start = System.currentTimeMillis();
        long end = start + seconds * 1000;
        List<Thread> all = new ArrayList<>();
        for (Load.Account a : crowd) {
            for (int t = 0; t < threads; t++) {
                all.add(Thread.ofVirtual().start(() -> {
                    while (System.currentTimeMillis() < end) {
                        Upload u = upload(a, heavy, start);
                        theirs.add(u);
                        if (u.code == 429) {
                            return; // his 60 of the hour are used
                        }
                    }
                }));
            }
        }
        Load.nap(1000);
        while (System.currentTimeMillis() < end) {
            long next = System.currentTimeMillis() + 4000;
            his.add(upload(person, phone, start));
            Load.nap(Math.max(0, next - System.currentTimeMillis()));
        }
        for (Thread t : all) {
            t.join();
        }
        System.out.println("SCENE " + name + ", " + seconds + " s");
        System.out.println("  theirs: " + answers(theirs));
        System.out.println("  his:    " + answers(his) + "; refused at second " + his.stream().filter(u -> u.code != 201).map(u -> u.at / 1000).toList());
        return (int) his.stream().filter(u -> u.code != 201).count();
    }

    private static String answers(List<Upload> uploads) {
        Map<Integer, Long> codes = new TreeMap<>();
        uploads.forEach(u -> codes.merge(u.code, 1L, Long::sum));
        List<Long> ms = uploads.stream().filter(u -> u.code == 201).map(Upload::ms).sorted().toList();
        return codes + (ms.isEmpty() ? "" : ", stored in " + ms.getFirst() + " / " + ms.get(ms.size() / 2) + " / " + ms.getLast() + " ms (fastest, middle, slowest)");
    }

    /** One upload; a stored picture is taken back, which is not part of the time. */
    private static Upload upload(Load.Account who, byte[] picture, long start) {
        long asked = System.currentTimeMillis();
        try {
            Load.Answer a = Load.call("POST", PHOTOS, who.access, Load.FORM, picture);
            Upload u = new Upload(a.code(), System.currentTimeMillis() - asked, asked - start);
            if (a.code() == 201) {
                Load.call("DELETE", PHOTOS + "/" + Load.find("\"id\":\"([^\"]+)\"", a.body()), who.access, null, null);
            }
            return u;
        } catch (Exception e) {
            return new Upload(0, System.currentTimeMillis() - asked, asked - start);
        }
    }

    private static Load.Account account() throws Exception {
        Load.Account a = new Load.Account("+91" + nextMobile++, new String[0]);
        a.login();
        return a;
    }
}
