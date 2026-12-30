package com.hsp.notification.email;

import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.error.ErrorCode;
import com.hsp.common.error.HspException;
import com.hsp.common.time.BusinessTime;
import com.hsp.notification.api.MailClass;
import com.hsp.notification.config.NotificationEmailProperties;
import com.hsp.notification.config.NotificationEmailProperties.Limits;
import com.hsp.notification.email.MailBudgetStore.AddressAttempt;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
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

    /** What {@link #takeForLoginCode} gave. */
    public enum LoginPlace {
        TAKEN,
        /** The mailbox has had its login codes of this hour. */
        ADDRESS_LIMIT,
        INSTALLATION_LIMIT,
        SOCIETY_LIMIT
    }

    static final Duration ADDRESS_WINDOW = Duration.ofHours(1);
    static final Duration SOCIETIES_KEPT = Duration.ofMinutes(10);
    /** On so many days, from today on, a message to a former mailbox may have its place (B-113, D-41). */
    static final int DAYS_TO_BOOK = 3;
    /** A message of a later day goes out a little after midnight, so that a clock that is slightly behind has the new day, too. */
    static final Duration AFTER_MIDNIGHT = Duration.ofMinutes(5);
    /** Warnings to the operator in one day (D-29). */
    static final int OPERATOR_PER_DAY = 20;
    private static final int WARN_PERCENT = 80;
    /** The property {@code limit} of {@link #noPlace}. */
    private static final String NO_PLACE_LIMIT = "account-mail";
    private static final Logger log = LoggerFactory.getLogger(MailBudget.class);

    private record Societies(int count, Instant readAt) {}

    /** What is read before the transaction: the day in India, the limit of the class and the share of one society. */
    private record Allowance(MailClass mailClass, LocalDate day, int limit, int share) {}

    /** {@code used}: the places of the class that are used now, of the whole installation. */
    private record Counted(Place place, int used) {}

    private record SocietyClass(MailClass mailClass, UUID society) {}

    private record ClassDay(MailClass mailClass, LocalDate day) {}

    private final MailBudgetStore store;
    private final Limits limits;
    private final AdvisoryLock locks;
    private final Clock clock;
    private final TransactionTemplate ownTx;
    private final TransactionTemplate tx;
    private final Set<ClassDay> warnedAt80 = ConcurrentHashMap.newKeySet();
    private final Set<ClassDay> warnedAt100 = ConcurrentHashMap.newKeySet();
    private final Map<SocietyClass, LocalDate> warnedSociety = new ConcurrentHashMap<>();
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
        Allowance allowance = allowance(mailClass);
        Counted counted = ownTx.execute(status -> {
            Counted c = takeCounters(allowance, society);
            if (c.place() != Place.TAKEN) {
                status.setRollbackOnly();
            }
            return c;
        });
        return report(allowance, society, counted);
    }

    /**
     * The same for an e-mail without which a request is worth nothing (B-091: the code of an address change): joins the transaction of the caller.
     * When there is no place the caller must throw, so that everything is rolled back, also what was taken here. The sender takes no second place
     * ({@code NotificationTypeDefinition.placeTakenByRequest}).
     *
     * @return empty when the place was taken, else the time when there are places again: the start of the next day in India
     */
    public Optional<Instant> takeInRequest(MailClass mailClass, UUID society) {
        Allowance allowance = allowance(mailClass);
        Counted counted = tx.execute(status -> takeCounters(allowance, society));
        return report(allowance, society, counted) == Place.TAKEN ? Optional.empty() : Optional.of(BusinessTime.startOfDay(allowance.day().plusDays(1)));
    }

    /**
     * B-113: the place of a message to a former mailbox ({@link MailClass#CHANGED}), taken in the transaction of the change on the first of today and the next
     * two days that has one for the installation and for the society. Each day is taken all or none. Nothing takes this place away again, so the message
     * cannot stay without a mail, whatever is changed afterwards. When no day has a place the caller must throw {@link #noPlace}, so that nothing is changed.
     */
    public Booking bookInRequest(UUID society) {
        Allowance today = allowance(MailClass.CHANGED);
        for (int ahead = 0; ahead < DAYS_TO_BOOK; ahead++) {
            Allowance a = new Allowance(today.mailClass(), today.day().plusDays(ahead), today.limit(), today.share());
            // a day that the share of the society refuses gives its place of the installation back, inside the transaction of the change
            Counted counted = store.allOrNone(() -> takeCounters(a, society), c -> c.place() == Place.TAKEN);
            if (counted.place() != Place.SOCIETY_LIMIT) {
                warn(a.mailClass(), today.day(), a.day(), counted.used(), a.limit());
            }
            if (counted.place() == Place.TAKEN) {
                return new Booking(ahead == 0 ? null : BusinessTime.startOfDay(a.day()).plus(AFTER_MIDNIGHT), null);
            }
        }
        if (firstToday(MailClass.CHANGED, society, today.day())) {
            log.warn("The society {} has no place for a message to a former mailbox on {} days: changes of a login address are refused until tomorrow", society, DAYS_TO_BOOK);
        }
        return new Booking(null, BusinessTime.startOfDay(today.day().plusDays(1)));
    }

    /**
     * What {@link #bookInRequest} gave.
     *
     * @param sendAfter null: today, at once; else when the message of a later day goes out
     * @param retryAt null when a place was taken; else when there may be one again, the start of the next day in India
     */
    public record Booking(Instant sendAfter, Instant retryAt) {}

    /** AC-B091.5, AC-B113.2: the refusal of a request whose mail has no place; it rolls everything back. */
    public static HspException noPlace(Instant now, Instant retryAt) {
        return waitUntil(now, retryAt, "No place for a mail about a login address").with("limit", NO_PLACE_LIMIT).withDetail("error.RATE_LIMITED." + NO_PLACE_LIMIT);
    }

    /** {@code RATE_LIMITED} with the time from which a new try makes sense. */
    public static HspException waitUntil(Instant now, Instant retryAt, String logMessage) {
        return new HspException(ErrorCode.RATE_LIMITED, logMessage).with("retryAt", retryAt.toString())
                .with("retryAfterSeconds", Math.max(1, Duration.between(now, retryAt).toSeconds()));
    }

    /**
     * Takes every place of one login code, in one transaction of its own and all or none (design 5.3): the place of the mailbox, of the
     * installation and of the society. A roll-back is the only way back, because the application role may not delete a counter row. So a refused
     * code uses no place of the mailbox, and a full mailbox uses no place of the society. Call it outside a transaction and with no lock held;
     * the lock of the mailbox is always the last advisory lock (design 7.3). Only caller: {@link MailLoginCodePlaces}.
     *
     * @param known the code was asked for by a known request (B-095, ADR-006): only such a one may use the places of the mailbox that are kept for them
     */
    public LoginPlace takeForLoginCode(String addressHash, UUID society, boolean known) {
        Allowance allowance = allowance(MailClass.LOGIN);
        // empty: the mailbox is full; nothing was written and nothing is logged (a line would be a trace of one person, AC-14.3)
        Optional<Counted> counted = ownTx.execute(status -> {
            if (takeAddress(Purpose.LOGIN, addressHash, known).isPresent()) {
                return Optional.empty();
            }
            Counted c = takeCounters(allowance, society);
            if (c.place() != Place.TAKEN) {
                status.setRollbackOnly();
            }
            return Optional.of(c);
        });
        if (counted.isEmpty()) {
            return LoginPlace.ADDRESS_LIMIT;
        }
        return switch (report(allowance, society, counted.get())) {
            case TAKEN -> LoginPlace.TAKEN;
            case INSTALLATION_LIMIT -> LoginPlace.INSTALLATION_LIMIT;
            case SOCIETY_LIMIT -> LoginPlace.SOCIETY_LIMIT;
        };
    }

    /**
     * Takes one place for a code to this target address: empty when it was taken, else the time when the next code may be asked for.
     * Joins the transaction of the caller, so a request that fails takes nothing. The address comes only as its keyed hash.
     */
    public Optional<Instant> takeForAddress(Purpose purpose, String addressHash) {
        return tx.execute(status -> takeAddress(purpose, addressHash, false));
    }

    /** So many in the hour in all; of the login codes a few are kept for known requests (B-095), so all others together get only the rest. */
    private Optional<Instant> takeAddress(Purpose purpose, String addressHash, boolean known) {
        int max = purpose == Purpose.LOGIN ? limits.loginCodesPerAddressHour() : limits.proofCodesPerAddressHour();
        int maxNotKnown = purpose == Purpose.LOGIN ? max - limits.loginCodesKeptForKnown() : max;
        locks.lock("mail-address:" + addressHash);
        Instant now = clock.instant();
        List<AddressAttempt> recent = store.addressAttempts(addressHash, purpose, now.minus(ADDRESS_WINDOW), max);
        if (recent.size() >= max) {
            return Optional.of(recent.get(max - 1).at().plus(ADDRESS_WINDOW));
        }
        List<AddressAttempt> notKnown = recent.stream().filter(a -> !a.known()).toList();
        if (!known && notKnown.size() >= maxNotKnown) {
            return Optional.of(notKnown.get(maxNotKnown - 1).at().plus(ADDRESS_WINDOW));
        }
        store.addAddressAttempt(addressHash, purpose, now, known);
        return Optional.empty();
    }

    /** The two counter rows, always in this order: the installation, then the society. A refusal must be rolled back by the caller. */
    private Counted takeCounters(Allowance a, UUID society) {
        OptionalInt all = store.take(a.day(), a.mailClass(), MailBudgetStore.INSTALLATION, a.limit());
        if (all.isEmpty()) {
            return new Counted(Place.INSTALLATION_LIMIT, a.limit());
        }
        if (a.mailClass().sharedBetweenSocieties() && !MailBudgetStore.INSTALLATION.equals(society) && store.take(a.day(), a.mailClass(), society, a.share()).isEmpty()) {
            return new Counted(Place.SOCIETY_LIMIT, 0);
        }
        return new Counted(Place.TAKEN, all.getAsInt());
    }

    private Allowance allowance(MailClass mailClass) {
        int limit = limitOf(mailClass);
        int share = mailClass.sharedBetweenSocieties() ? share(limit, floorOf(mailClass), activeSocieties()) : limit;
        return new Allowance(mailClass, BusinessTime.today(clock), limit, share);
    }

    /** The log lines, after the transaction. */
    private Place report(Allowance a, UUID society, Counted counted) {
        if (counted.place() == Place.SOCIETY_LIMIT) {
            warnSociety(a, society);
        } else {
            warn(a.mailClass(), a.day(), a.day(), counted.used(), a.limit());
        }
        return counted.place();
    }

    private int limitOf(MailClass mailClass) {
        return switch (mailClass) {
            case LOGIN -> limits.loginPerDay();
            case ACCOUNT -> limits.accountPerDay();
            case OTHER -> limits.otherPerDay();
            case OPERATOR -> OPERATOR_PER_DAY;
            case CHANGED -> limits.changedPerDay();
        };
    }

    private int floorOf(MailClass mailClass) {
        return switch (mailClass) {
            case LOGIN, OTHER -> limits.societyFloor();
            case ACCOUNT -> limits.accountSocietyFloor();
            case CHANGED -> limits.changedSocietyFloor();
            case OPERATOR -> OPERATOR_PER_DAY; // it has no share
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

    /**
     * Design 5.3 (N-10): the first refusal of a day because a society has used its share, once per class, society and server. The line is for the
     * operator: the id of the society, the share and the class, never a person, a number, an address or a hash.
     */
    private void warnSociety(Allowance a, UUID society) {
        if (firstToday(a.mailClass(), society, a.day())) {
            log.warn("The society {} has used its share of {} e-mails of the class {} for today: its further e-mails of this class are skipped until midnight",
                    society, a.share(), a.mailClass());
        }
    }

    private boolean firstToday(MailClass mailClass, UUID society, LocalDate today) {
        return !today.equals(warnedSociety.put(new SocietyClass(mailClass, society), today));
    }

    /**
     * AC-2.4: one line at 80 % and one when the limit is reached, per class, day and server; no society, no number, no address. {@code day} is later than today
     * only for a booked place (B-113).
     */
    private void warn(MailClass mailClass, LocalDate today, LocalDate day, int used, int limit) {
        if (used >= limit) {
            if (first(warnedAt100, mailClass, today, day)) {
                log.warn("The daily e-mail limit of {} is reached for the class {}{}: further e-mails of this class {}", limit, mailClass, on(today, day),
                        mailClass == MailClass.CHANGED ? "go out on the next day that has a place" : "are skipped today");
            }
        } else if (used * 100L >= limit * (long) WARN_PERCENT && first(warnedAt80, mailClass, today, day)) {
            log.warn("{} % of the daily e-mail limit of {} is used for the class {}{}", WARN_PERCENT, limit, mailClass, on(today, day));
        }
    }

    private static String on(LocalDate today, LocalDate day) {
        return day.equals(today) ? "" : " on " + day;
    }

    private static boolean first(Set<ClassDay> warned, MailClass mailClass, LocalDate today, LocalDate day) {
        warned.removeIf(w -> w.day().isBefore(today));
        return warned.add(new ClassDay(mailClass, day));
    }
}
