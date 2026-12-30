package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.dto.ClientType;
import com.hsp.auth.store.KnownDeviceStore;
import com.hsp.auth.store.OperatorPassStore;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.IntStream;
import org.springframework.stereotype.Service;

/**
 * The devices on which a number logged in (F-025 AC-12.3, design 5.9, D-9). The device keeps a random mark for each of its last five people
 * (B-090, ADR-006 amendment of 2026-12-28); the server keeps only a keyed hash of each mark, together with the keyed hash of the number. When the
 * codes of a number are used up, by a stranger for example, a known device still gets a few. A mark proves nothing else: it is no login, and the
 * codes go to the registered mailbox as always.
 *
 * <p>The device holds the marks as one text, joined by dots, the newest first. Only this class makes and reads that text; the clients store it as
 * it is. Nothing in the database says which people share a device.
 *
 * <p>The methods take part in the caller's transaction.
 */
@Service
public class KnownDevices {

    static final int MOST_PER_PERSON = 10;
    /** People one device remembers (D-15). The text has at most 5 x 43 characters and 4 dots: 219. */
    static final int MOST_PEOPLE = 5;
    private static final String DOT = ".";
    /** One to five marks of 256 random bits in base64url. Anything else is treated like no mark at all, so a damaged text never stops a login. */
    private static final Pattern MARKS = Pattern.compile("[A-Za-z0-9_-]{43}(\\.[A-Za-z0-9_-]{43}){0," + (MOST_PEOPLE - 1) + "}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final KnownDeviceStore store;
    private final OperatorPassStore passes;
    private final HmacHasher hasher;
    private final HspAuthProperties props;

    public KnownDevices(KnownDeviceStore store, OperatorPassStore passes, HmacHasher hasher, HspAuthProperties props) {
        this.store = store;
        this.passes = passes;
        this.hasher = hasher;
        this.props = props;
    }

    /** Whether the number logged in on this device lately. One statement with five hashes for every request, also without a mark. */
    boolean isKnown(String deviceText, String mobileHash, Instant now) {
        return store.isKnown(fiveHashes(marksIn(deviceText)), mobileHash, now.minus(props.deviceTtl()));
    }

    /**
     * After a login: the text this device has to keep. The mark that is known for this person stays the same and moves to the front; otherwise he
     * gets a new one, and the device of the person that was not used for the longest time is forgotten when he has more than ten. The marks of the
     * other people stay behind it, the last login first; the sixth person pushes out the one who logged in longest ago. A mark that is over is left out,
     * so it takes no place of a person who still uses the device.
     */
    String issueOrRefresh(String deviceText, String mobileHash, UUID personId, ClientType client, Instant now) {
        Instant after = now.minus(props.deviceTtl());
        List<String> marks = marksIn(deviceText);
        Map<String, String> numbers = store.numbersOf(fiveHashes(marks), after);
        Optional<String> his = marks.stream().filter(m -> mobileHash.equals(numbers.get(hash(m))))
                .filter(m -> store.refresh(hash(m), mobileHash, personId, after, now)).findFirst();
        List<String> kept = new ArrayList<>();
        kept.add(his.orElseGet(() -> issue(mobileHash, personId, client, now)));
        marks.stream().filter(m -> numbers.containsKey(hash(m)) && !mobileHash.equals(numbers.get(hash(m)))).limit(MOST_PEOPLE - 1L).forEach(kept::add);
        return String.join(DOT, kept);
    }

    private String issue(String mobileHash, UUID personId, ClientType client, Instant now) {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String fresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        store.insert(hash(fresh), mobileHash, personId, client, now);
        store.keepNewest(personId, MOST_PER_PERSON);
        return fresh;
    }

    /** His access ended, or somebody else changed his number or his address: no device is known for him any more, and no
     * network address either (B-089). The marks of other people stay. */
    void forget(UUID personId) {
        store.forget(personId);
        passes.forget(personId);
    }

    /** The marks in the text of a device, the newest first; none when the text is missing, damaged or too long. */
    static List<String> marksIn(String deviceText) {
        return deviceText != null && MARKS.matcher(deviceText).matches() ? List.of(deviceText.split("\\.")).stream().distinct().toList() : List.of();
    }

    /** Always five, so that the work does not depend on what the caller sent; a missing mark counts as the empty one, which no device has. */
    private List<String> fiveHashes(List<String> marks) {
        return IntStream.range(0, MOST_PEOPLE).mapToObj(i -> hash(i < marks.size() ? marks.get(i) : "")).toList();
    }

    private String hash(String mark) {
        return hasher.hash("device:" + mark);
    }
}
