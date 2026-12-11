package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.store.LoginCodeStore;
import com.hsp.auth.store.LoginCodeStore.FailureTotals;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The warning of design 14.3 rule 6: somebody with many addresses is not stopped by the limit per address, but noticed.
 * From {@code wrong-codes-warn-day} wrong codes in the whole system in 24 hours, one WARN line is written, at most once an
 * hour. The line holds numbers only: no hash, no address and no mobile number.
 *
 * <p>The time of the last line is kept in memory. A time in the future (a test clock that jumped back) counts as "never".
 */
@Component
public class WrongCodeWatch {

    static final Duration PAUSE = Duration.ofHours(1);
    private static final Logger log = LoggerFactory.getLogger(WrongCodeWatch.class);

    private final LoginCodeStore store;
    private final HspAuthProperties props;
    private final Clock clock;
    private final AtomicReference<Instant> lastWarning = new AtomicReference<>();

    public WrongCodeWatch(LoginCodeStore store, HspAuthProperties props, Clock clock) {
        this.store = store;
        this.props = props;
        this.clock = clock;
    }

    /** Call after the commit of a wrong code. Never throws: the login answer does not depend on the warning. */
    public void afterWrongCode() {
        try {
            Instant now = clock.instant();
            Instant last = lastWarning.get();
            if (last != null && !last.isAfter(now) && Duration.between(last, now).compareTo(PAUSE) < 0) {
                return;
            }
            FailureTotals totals = store.failureTotalsSince(now.minus(Duration.ofHours(24)));
            if (totals.wrongCodes() >= props.wrongCodesWarnDay() && lastWarning.compareAndSet(last, now)) {
                log.warn("Many wrong login codes: {} in 24 hours from {} addresses", totals.wrongCodes(), totals.addresses());
            }
        } catch (RuntimeException e) {
            log.debug("The check for many wrong codes failed ({})", e.getClass().getSimpleName());
        }
    }
}
