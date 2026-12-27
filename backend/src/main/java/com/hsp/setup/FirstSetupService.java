package com.hsp.setup;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.EmailAddress;
import com.hsp.common.contact.MobileNumber;
import com.hsp.common.db.AdvisoryLock;
import com.hsp.common.security.KeyedHasher;
import com.hsp.common.security.OperatorAuthentication;
import com.hsp.common.tenancy.SocietyContext;
import com.hsp.people.entity.Member;
import com.hsp.people.service.PeopleCommandService;
import com.hsp.society.store.SocietyStore;
import java.time.Clock;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * The one-time set-up (US-4): one society and its first Society Admin (status Invited). Everything happens in one
 * transaction, under a lock, so two operators at once cannot create two societies, and a failure creates nothing. The
 * society is inserted first by direct SQL with its final id, and the rest runs in that society's context (design 5.6).
 */
@Service
public class FirstSetupService {

    /** What the set-up did. */
    public enum Result {
        CREATED,
        ALREADY_SET_UP
    }

    /** The inputs, checked: a message for the operator when one is wrong. */
    public record Input(String societyName, String adminName, MobileNumber adminMobile, EmailAddress adminEmail) {

        public static Input validated(String societyName, String adminName, String adminMobile, String adminEmail) {
            String society = societyName == null ? "" : societyName.trim();
            String admin = adminName == null ? "" : adminName.trim();
            if (society.length() < 2 || society.length() > 150) {
                throw new IllegalArgumentException("The society name must have 2 to 150 characters (HSP_SETUP_SOCIETY_NAME).");
            }
            if (admin.length() < 2 || admin.length() > 100) {
                throw new IllegalArgumentException("The admin name must have 2 to 100 characters (HSP_SETUP_ADMIN_NAME).");
            }
            MobileNumber mobile = MobileNumber.parse(adminMobile).orElseThrow(() -> new IllegalArgumentException(
                    "The admin mobile number is not a valid Indian mobile number (HSP_SETUP_ADMIN_MOBILE)."));
            EmailAddress email = EmailAddress.parse(adminEmail).orElseThrow(() -> new IllegalArgumentException(
                    "The admin needs a valid e-mail address, the login codes go there (HSP_SETUP_ADMIN_EMAIL)."));
            return new Input(society, admin, mobile, email);
        }
    }

    private final SocietyStore societies;
    private final PeopleCommandService people;
    private final AdvisoryLock lock;
    private final AuditLog audit;
    private final TransactionTemplate tx;
    private final Clock clock;
    private final KeyedHasher hasher;

    public FirstSetupService(SocietyStore societies, PeopleCommandService people, AdvisoryLock lock, AuditLog audit,
            TransactionTemplate tx, Clock clock, KeyedHasher hasher) {
        this.hasher = hasher;
        this.societies = societies;
        this.people = people;
        this.lock = lock;
        this.audit = audit;
        this.tx = tx;
        this.clock = clock;
    }

    /** Runs as the operator: the audit columns and the audit log say {@code operator}. */
    public Result setUp(Input input) {
        UUID societyId = UUID.randomUUID();
        var previous = SecurityContextHolder.getContext().getAuthentication();
        SecurityContextHolder.getContext().setAuthentication(new OperatorAuthentication());
        try {
            // runAs outside the transaction: Hibernate fixes the society when the transaction starts
            Result result = SocietyContext.runAs(societyId, () -> tx.execute(status -> {
                lock.lock("first-setup");
                if (societies.anyExists()) {
                    return Result.ALREADY_SET_UP;
                }
                societies.insert(societyId, input.societyName(), clock.instant(), OperatorAuthentication.NAME);
                Member admin = people.createFirstAdmin(input.adminName(), input.adminMobile(), input.adminEmail());
                audit.record(AuditAction.SETUP, societyId, new AuditLog.Target("member", admin.getId()),
                        Map.of("society", input.societyName(), "adminMobile", input.adminMobile().masked(), "adminEmail", input.adminEmail().masked(),
                                "path", "OPERATOR", "emailHash", hasher.hash(input.adminEmail().hashKey())));
                return Result.CREATED;
            }));
            return result;
        } finally {
            SecurityContextHolder.getContext().setAuthentication(previous);
        }
    }
}
