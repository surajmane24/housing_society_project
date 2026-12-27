package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.dto.ClientType;
import com.hsp.auth.store.KnownDeviceStore;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;

/**
 * The devices on which a number logged in (F-025 AC-12.3, design 5.9, D-9). The device keeps a random mark; the server keeps only a keyed hash of
 * it, together with the keyed hash of the number. When the codes of the number are used up, by a stranger for example, a known device still
 * gets a few. The mark proves nothing else: it is no login, and the codes go to the registered mailbox as always.
 *
 * <p>The methods take part in the caller's transaction.
 */
@Service
public class KnownDevices {

    static final int MOST_PER_PERSON = 10;
    /** 256 random bits in base64url. Anything else is treated like no mark at all, so a damaged one never stops a login. */
    private static final Pattern MARK = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final KnownDeviceStore store;
    private final HmacHasher hasher;
    private final HspAuthProperties props;

    public KnownDevices(KnownDeviceStore store, HmacHasher hasher, HspAuthProperties props) {
        this.store = store;
        this.hasher = hasher;
        this.props = props;
    }

    /** Whether the number logged in on this device lately. The same statement for every request, also without a mark. */
    boolean isKnown(String mark, String mobileHash, Instant now) {
        return store.isKnown(hash(mark), mobileHash, now.minus(props.deviceTtl()));
    }

    /**
     * After a login: the mark this device has to keep. A mark that is known for this number stays the same; otherwise there is a new one, and the
     * device of the person that was not used for the longest time is forgotten when he has more than ten.
     */
    String issueOrRefresh(String mark, String mobileHash, UUID personId, ClientType client, Instant now) {
        if (store.refresh(hash(mark), mobileHash, personId, now.minus(props.deviceTtl()), now)) {
            return mark;
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String fresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        store.insert(hash(fresh), mobileHash, personId, client, now);
        store.keepNewest(personId, MOST_PER_PERSON);
        return fresh;
    }

    /** His access ended, or somebody else changed his number or his address: no device is known any more. */
    void forget(UUID personId) {
        store.forget(personId);
    }

    private String hash(String mark) {
        return hasher.hash("device:" + (mark != null && MARK.matcher(mark).matches() ? mark : ""));
    }
}
