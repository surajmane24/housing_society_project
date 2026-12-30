package com.hsp.notification.device;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.security.DataCipher;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.common.tenancy.StartRefusedException;
import com.hsp.notification.api.DeviceTokenKeys;
import com.hsp.notification.device.DeviceStore.Chunk;
import com.hsp.notification.device.DeviceStore.KeyInUse;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The stored push tokens and their key (B-044, ADR-016 amendment 2026-12-30). Before the server opens its port: does the key fit the rows? After the start and once an
 * hour: rows from before V40 are encrypted. The command {@code rekey-data}: rows with a former key get the current one. All of it in chunks, each in a transaction of
 * its own, so a stop in the middle loses nothing and the next run goes on; a token that cannot be read is never touched.
 */
@Component
@EnableScheduling
public class PushTokenEncryption implements DeviceTokenKeys, SmartInitializingSingleton {

    static final int CHUNK = 200;
    private static final int SAMPLE = 20;
    private static final UUID BEFORE_ALL = new UUID(0, 0);
    private static final Logger log = LoggerFactory.getLogger(PushTokenEncryption.class);

    private final DeviceStore store;
    private final DataCipher cipher;
    private final AdvisoryLock locks;
    private final AuditLog audit;
    private final TransactionTemplate tx;
    private final boolean on;

    public PushTokenEncryption(DeviceStore store, DataCipher cipher, AdvisoryLock locks, AuditLog audit, PlatformTransactionManager transactions, Environment environment,
            @Value("${hsp.notification.token-step-enabled:true}") boolean enabled) {
        this.store = store;
        this.cipher = cipher;
        this.locks = locks;
        this.audit = audit;
        this.tx = new TransactionTemplate(transactions);
        this.on = enabled && !environment.containsProperty("hsp.command"); // a command ends by itself, and one of them repairs what the check finds
    }

    @Override
    public void afterSingletonsInstantiated() {
        if (on) {
            checkKeys();
        }
    }

    /**
     * A key that has the number of the stored tokens and opens none of them is a mistake of the operator: going on would write new tokens under a number that has two
     * keys. A number this server does not know is only said: those phones get no push until their key is back or the app registers again.
     */
    void checkKeys() {
        Map<Integer, Long> unknown = new TreeMap<>();
        Map<Integer, Boolean> readable = new TreeMap<>();
        for (KeyInUse use : store.keysInUse()) {
            if (use.key() == null) {
                continue;
            }
            if (!cipher.has(use.key())) {
                unknown.merge(use.key(), use.devices(), Long::sum);
            } else if (!Boolean.TRUE.equals(readable.get(use.key()))) {
                Optional<Boolean> any = SocietyContext.runAs(use.society(), () -> tx.execute(s -> store.anyReadable(use.key(), SAMPLE)));
                any.ifPresent(a -> readable.put(use.key(), a));
            }
        }
        readable.forEach((key, fits) -> {
            if (!fits) {
                throw new StartRefusedException("The server does not start: the data key number " + key + " (HSP_DATA_KEY or HSP_DATA_KEY_OLD) is not the key that the stored push tokens"
                        + " were written with. Nothing was changed. Use that key again, or give the new key a new number in HSP_DATA_KEY_ID, see README, \"The data key\".");
            }
        });
        unknown.forEach((key, devices) -> log.error("{} phones get no push: their tokens were written with the data key number {}, and this server does not have it. They stay stored;"
                + " put the key into HSP_DATA_KEY_OLD (README, \"The data key\")", devices, key));
    }

    @EventListener(ApplicationReadyEvent.class)
    public void afterTheStart() {
        step();
    }

    /** A server of an older version beside this one can still write a readable token. */
    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.HOURS)
    public void everyHour() {
        step();
    }

    private void step() {
        if (!on) {
            return;
        }
        try {
            encryptOldRows();
        } catch (RuntimeException e) {
            log.error("Push tokens could not be encrypted ({}); the next try is in an hour", e.getClass().getSimpleName());
        }
    }

    /** The number of rows that were readable and are encrypted now. Two servers at once: one of them does it. */
    int encryptOldRows() {
        int changed = run(use -> use.key() == null, true).changed();
        if (changed > 0) {
            log.info("{} push tokens are stored encrypted now, with the data key number {}", changed, cipher.currentKey());
        }
        return changed;
    }

    /** Again when a row was passed over because its phone was just registering, or an older server wrote one meanwhile. */
    @Override
    public Result renew() {
        Predicate<KeyInUse> former = use -> use.key() == null || use.key() != cipher.currentKey();
        int changed = 0;
        Result last;
        long left;
        int tries = 0;
        do {
            last = run(former, false);
            changed += last.changed();
            left = store.keysInUse().stream().filter(former).mapToLong(KeyInUse::devices).sum();
        } while (left > last.keyMissing() + last.keyWrong() && ++tries < 3);
        return new Result(changed, last.keyMissing(), last.keyWrong(), (int) Math.max(0, left - last.keyMissing() - last.keyWrong()));
    }

    @Override
    public int currentKey() {
        return cipher.currentKey();
    }

    private Result run(Predicate<KeyInUse> wanted, boolean oldRowsOnly) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            throw new IllegalStateException("Each chunk is a transaction of its own; call it outside one");
        }
        List<UUID> societies = store.keysInUse().stream().filter(wanted).map(KeyInUse::society).distinct().toList();
        int changed = 0;
        int missing = 0;
        int wrong = 0;
        for (UUID society : societies) {
            UUID after = BEFORE_ALL;
            while (after != null) {
                UUID from = after;
                Chunk chunk = SocietyContext.runAs(society, () -> tx.execute(s -> chunk(society, from, oldRowsOnly)));
                changed += chunk.changed();
                missing += chunk.keyMissing();
                wrong += chunk.keyWrong();
                after = chunk.last();
            }
        }
        return new Result(changed, missing, wrong, 0);
    }

    private Chunk chunk(UUID society, UUID after, boolean oldRowsOnly) {
        String lock = "push-token-encryption";
        if (!oldRowsOnly) {
            locks.lock(lock);
        } else if (!locks.tryLock(lock)) {
            return new Chunk(0, 0, 0, null); // another server is at it; what it leaves is done in an hour
        }
        Chunk chunk = store.encryptNext(after, oldRowsOnly, CHUNK);
        if (!oldRowsOnly && chunk.changed() > 0) {
            audit.record(AuditAction.DATA_KEY_CHANGED, society, new AuditLog.Target("push_tokens", null), Map.of("changed", chunk.changed(), "keyNumber", cipher.currentKey()));
        }
        return chunk;
    }
}
