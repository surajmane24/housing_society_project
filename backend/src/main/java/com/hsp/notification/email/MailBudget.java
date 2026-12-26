package com.hsp.notification.email;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.time.BusinessTime;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.config.NotificationEmailProperties.Limits;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * How many e-mails may still go out (F-025 US-2, design 5.3; B-045): a daily limit per {@link MailClass}, a share of it per society, and a
 * limit of codes per target address, whoever asks. Every place is a row in the database, taken once before the mail is handed over, so
 * the limits hold with two servers and after a restart (AC-2.7). The day is the day in Asia/Kolkata (AC-2.8).
 */
@Component
public class MailBudget {

    /** What a code is mailed for; each purpose has its own limit per target address and hour (AC-2.5). */
    public enum Purpose { LOGIN, PROOF }

    public enum Place {
        TAKEN,
        /** The class has reached its limit for the whole installation. */
        INSTALLATION_LIMIT,
        /** The society has used its share of the class; other societies go on. */
        SOCIETY_LIMIT
    }

    static final Duration ADDRESS_WINDOW = Duration.ofHours(1);
    static final Duration SOCIETIES_KEPT = Duration.ofMinutes(10);
    private static final int WARN_PERCENT = 80;
    private static final Logger log = LoggerFactory.getLogger(MailBudget.class);

    private record Societies(int count, Instant readAt) {}

    private final MailBudgetStore store;
    private final Limits limits;
    private final AdvisoryLock locks;
    private final Clock clock;
    private final TransactionTemplate ownTx;
    private final TransactionTemplate tx;
    private final Map<MailClass, LocalDate> warnedAt80 = new ConcurrentHashMap<>();
    private final Map<MailClass, LocalDate> warnedAt100 = new ConcurrentHashMap<>();
    private volatile Societies societies;

    public MailBudget(MailBudgetStore store, NotificationEmailProperties properties, AdvisoryLock locks, Clock clock,
            PlatformTransactionManager transactions) {
        this.store = store;
        this.limits = properties.limits();
        this.locks = locks;
        this.clock = clock;
        // a refused share gives the place of the installation back by a roll-back, which must never touch a transaction of the caller
        this.ownTx = new TransactionTemplate(transactions);
        this.ownTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.tx = new TransactionTemplate(transactions);
    }

    /**
     * Takes one place of the day for one e-mail of this society, in a short transaction of its own. Call it outside a transaction, just
     * before the mail is handed over.
     */
    public Place take(MailClass mailClass, UUID society) {
        LocalDate today = BusinessTime.today(clock);
        int limit = limitOf(mailClass);
        int share = mailClass.sharedBetweenSocieties() ? share(limit, limits.societyFloor(), activeSocieties()) : limit;
        // -1: the installation limit; 0: the share of the society; otherwise the places used now
        Integer used = ownTx.execute(status -> {
            OptionalInt all = store.take(today, mailClass, MailBudgetStore.INSTALLATION, limit);
            if (all.isEmpty()) {
                return -1;
            }
            if (mailClass.sharedBetweenSocieties() && store.take(today, mailClass, society, share).isEmpty()) {
                status.setRollbackOnly();
                return 0;
            }
            return all.getAsInt();
        });
        if (used == null || used < 0) {
            warn(mailClass, today, limit, limit);
            return Place.INSTALLATION_LIMIT;
        }
        if (used == 0) {
            return Place.SOCIETY_LIMIT;
        }
        warn(mailClass, today, used, limit);
        return Place.TAKEN;
    }

    /**
     * Takes one place for a code to this target address: empty when it was taken, else the time when the next code may be asked for.
     * Joins the transaction of the caller, so a request that fails takes nothing. The address comes only as its keyed hash.
     */
    public Optional<Instant> takeForAddress(Purpose purpose, String addressHash) {
        int max = purpose == Purpose.LOGIN ? limits.loginCodesPerAddressHour() : limits.proofCodesPerAddressHour();
        return tx.execute(status -> {
            locks.lock("mail-address:" + addressHash);
            Instant now = clock.instant();
            List<Instant> recent = store.addressAttempts(addressHash, purpose, now.minus(ADDRESS_WINDOW), max);
            if (recent.size() >= max) {
                return Optional.of(recent.get(max - 1).plus(ADDRESS_WINDOW));
            }
            store.addAddressAttempt(addressHash, purpose, now);
            return Optional.empty();
        });
    }

    private int limitOf(MailClass mailClass) {
        return switch (mailClass) {
            case LOGIN -> limits.loginPerDay();
            case ACCOUNT -> limits.accountPerDay();
            case OTHER -> limits.otherPerDay();
        };
    }

    /** AC-2.6: the limit divided by the active societies, at least the floor, at most the limit; one society has the whole limit. */
    static int share(int limit, int floor, int activeSocieties) {
        return Math.min(limit, Math.max(floor, limit / Math.max(1, activeSocieties)));
    }

    private int activeSocieties() {
        Instant now = clock.instant();
        Societies known = societies;
        if (known == null || now.isBefore(known.readAt()) || !now.isBefore(known.readAt().plus(SOCIETIES_KEPT))) {
            known = new Societies(store.activeSocieties(), now);
            societies = known;
        }
        return known.count();
    }

    /** AC-2.4: one line at 80 % and one when the limit is reached, per class, day and server; no society, no number, no address. */
    private void warn(MailClass mailClass, LocalDate today, int used, int limit) {
        if (used >= limit) {
            if (!today.equals(warnedAt100.put(mailClass, today))) {
                log.warn("The daily e-mail limit of {} is reached for the class {}: further e-mails of this class are skipped today", limit, mailClass);
            }
        } else if (used * 100L >= limit * (long) WARN_PERCENT && !today.equals(warnedAt80.put(mailClass, today))) {
            log.warn("{} % of the daily e-mail limit of {} is used for the class {}", WARN_PERCENT, limit, mailClass);
        }
    }
}
