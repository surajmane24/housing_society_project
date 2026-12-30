package com.hsp.auth.service;

import com.hsp.auth.config.HspAuthProperties;
import com.hsp.auth.store.LoginCodeStore;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MailNaming;
import com.hsp.common.contact.MobileNumber;
import com.hsp.people.store.AccessDirectory;
import com.hsp.people.store.AccessDirectory.LoginAccess;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * The first background stage of a login code (F-025 D-2, design 5.4), after the request was answered: who is it, has he an address, is there a
 * mail place. Only then the row is <b>armed</b>, that is bound to the address and usable; a row that was never armed logs nobody in.
 *
 * <p>It has no transaction and no lock of its own: three short ones follow each other. The places are taken before arming, so a code without a
 * place can never be used. A change of the address in between is caught by the binding to the hash of the address, not by a lock (design 7.2).
 * It logs nothing that tells an unknown number from a person without an address, or from a full mailbox (AC-4.8).
 */
@Component
public class LoginCodeResolver {

    private static final Logger log = LoggerFactory.getLogger(LoginCodeResolver.class);

    /** A stored code request and its code, in memory only. {@code known}: it came from a device that is known for the number, or from the
     * network address the operator opened for it (B-089, B-095). */
    public record Pending(UUID codeRequestId, MobileNumber mobile, String code, boolean known) {

        @Override
        public String toString() {
            return "Pending[hidden]";
        }
    }

    private final AccessDirectory directory;
    private final LoginCodePlaces places;
    private final LoginCodeStore store;
    private final HmacHasher hasher;
    private final HspAuthProperties props;
    private final Clock clock;

    public LoginCodeResolver(AccessDirectory directory, LoginCodePlaces places, LoginCodeStore store, HmacHasher hasher, HspAuthProperties props,
            Clock clock) {
        this.directory = directory;
        this.places = places;
        this.store = store;
        this.hasher = hasher;
        this.props = props;
        this.clock = clock;
    }

    /** The mail to send, or empty when nothing is to be sent. Never throws. */
    public Optional<LoginCodeMail> resolve(Pending pending) {
        try {
            Optional<LoginAccess> found = directory.findForLogin(pending.mobile(), clock.instant());
            Optional<EmailAddress> address = found.flatMap(f -> EmailAddress.parse(f.email()));
            if (address.isEmpty()) {
                return Optional.empty();
            }
            LoginAccess person = found.get();
            UUID society = person.access().societyId();
            String mailHash = hasher.hash(address.get().hashKey());
            if (places.take(mailHash, society, pending.known()) != LoginCodePlaces.Result.TAKEN || !store.arm(pending.codeRequestId(), mailHash)) {
                return Optional.empty();
            }
            String name = MailNaming.mayName(address.get(), person.email(), person.emailConfirmed()) ? person.personName() : null;
            return Optional.of(new LoginCodeMail(address.get().value(), name, person.societyName(), society, person.language(),
                    pending.code(), props.codeTtl()));
        } catch (RuntimeException e) {
            // the class only: the text of a database error can hold a value
            log.warn("A login code could not be prepared ({})", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }
}
