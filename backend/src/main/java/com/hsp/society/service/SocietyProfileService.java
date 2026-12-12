package com.hsp.society.service;

import com.hsp.common.audit.AuditAction;
import com.hsp.common.audit.AuditLog;
import com.hsp.common.contact.IndianPhone;
import com.hsp.common.contact.IndianState;
import com.hsp.common.error.FieldViolation;
import com.hsp.common.error.NotFoundException;
import com.hsp.common.error.ValidationFailedException;
import com.hsp.common.security.CurrentUser;
import com.hsp.common.security.Permission;
import com.hsp.common.time.BusinessTime;
import com.hsp.people.service.CallerCheck;
import com.hsp.society.dto.SocietyProfile;
import com.hsp.society.dto.SocietyProfileUpdate;
import com.hsp.society.entity.Society;
import com.hsp.society.repository.SocietyRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The society profile (F-003 US-2). The society is always the one of the session, never an id from the request. A write takes
 * the society lock first, checks the caller again, checks the version (BR-18), writes one audit row naming the fields (BR-16).
 * PAN and GSTIN are shown only with {@code SOCIETY_VIEW_TAX} (Q12). With {@code SocietyRepository}, the only class that may
 * use it (guard rail G-F3-1); other features call {@link SocietyService}.
 */
@Service
public class SocietyProfileService {

    private final SocietyRepository societies;
    private final CallerCheck callers;
    private final AuditLog audit;
    private final Clock clock;

    public SocietyProfileService(SocietyRepository societies, CallerCheck callers, AuditLog audit, Clock clock) {
        this.societies = societies;
        this.callers = callers;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public SocietyProfile get(CurrentUser caller) {
        return toProfile(load(caller), caller.can(Permission.SOCIETY_VIEW_TAX));
    }

    @Transactional
    public SocietyProfile update(CurrentUser caller, SocietyProfileUpdate request) {
        societies.findWithLockById(caller.societyId());
        callers.requireStillAllowed(caller, Permission.SOCIETY_EDIT);
        Society society = load(caller);
        society.requireVersion(request.version());

        String stateCode = clean(request.stateCode());
        validate(request, stateCode);
        String phoneText = clean(request.phone());
        String phone = phoneText == null ? null : IndianPhone.normalise(phoneText).orElse(null);

        Society before = copyOfValues(society);
        society.applyProfile(clean(request.name()), clean(request.registrationNo()), request.registrationDate(), clean(request.addressLine1()),
                clean(request.addressLine2()), clean(request.locality()), clean(request.city()), stateCode, clean(request.pinCode()),
                clean(request.email()), phone, upper(request.pan()), upper(request.gstin()), request.areaBasis());
        societies.saveAndFlush(society);

        List<String> changed = changedFields(before, society);
        if (!changed.isEmpty()) {
            // names only: the tax numbers and the address are not copied into the log (BR-16)
            audit.record(AuditAction.SOCIETY_PROFILE_CHANGED, society.getId(), new AuditLog.Target("society", society.getId()),
                    Map.of("fields", changed));
        }
        return toProfile(society, caller.can(Permission.SOCIETY_VIEW_TAX));
    }

    private void validate(SocietyProfileUpdate request, String stateCode) {
        List<FieldViolation> errors = new ArrayList<>();
        if (stateCode != null && !IndianState.isCode(stateCode)) {
            errors.add(new FieldViolation("stateCode", "validation.invalid"));
        }
        String name = clean(request.name());
        if (name != null && name.length() < 2) { // F-003/BUG-2: the length counts the stripped text
            errors.add(new FieldViolation("name", "validation.size"));
        }
        String phone = clean(request.phone());
        if (phone != null && IndianPhone.normalise(phone).isEmpty()) {
            errors.add(new FieldViolation("phone", "validation.phone"));
        }
        LocalDate today = BusinessTime.today(clock);
        if (request.registrationDate() != null && request.registrationDate().isAfter(today)) {
            errors.add(new FieldViolation("registrationDate", "validation.dateFuture"));
        }
        if (!errors.isEmpty()) {
            throw new ValidationFailedException("invalid society profile", errors);
        }
    }

    private Society load(CurrentUser caller) {
        return societies.findById(caller.societyId()).orElseThrow(() -> new NotFoundException("Society not found"));
    }

    private static SocietyProfile toProfile(Society s, boolean showTax) {
        return new SocietyProfile(s.getId(), s.getName(), s.getRegistrationNo(), s.getRegistrationDate(), s.getAddressLine1(),
                s.getAddressLine2(), s.getLocality(), s.getCity(), s.getStateCode(), s.getPinCode(), s.getEmail(), s.getPhone(),
                showTax ? s.getPan() : null, showTax ? s.getGstin() : null, s.getAreaBasis(), s.isProfileComplete(), s.getVersion());
    }

    /** An empty or blank text is stored as nothing. */
    private static String clean(String text) {
        if (text == null) {
            return null;
        }
        String t = text.strip();
        return t.isEmpty() ? null : t;
    }

    private static String upper(String text) {
        String t = clean(text);
        return t == null ? null : t.toUpperCase(Locale.ROOT);
    }

    /** The values before the change, as a map of field name to value, for the comparison. */
    private static Society copyOfValues(Society s) {
        Society copy = new Society(s.getName());
        copy.applyProfile(s.getName(), s.getRegistrationNo(), s.getRegistrationDate(), s.getAddressLine1(), s.getAddressLine2(),
                s.getLocality(), s.getCity(), s.getStateCode(), s.getPinCode(), s.getEmail(), s.getPhone(), s.getPan(), s.getGstin(),
                s.getAreaBasis());
        return copy;
    }

    private static List<String> changedFields(Society a, Society b) {
        Map<String, Boolean> same = new LinkedHashMap<>();
        same.put("name", Objects.equals(a.getName(), b.getName()));
        same.put("registrationNo", Objects.equals(a.getRegistrationNo(), b.getRegistrationNo()));
        same.put("registrationDate", Objects.equals(a.getRegistrationDate(), b.getRegistrationDate()));
        same.put("addressLine1", Objects.equals(a.getAddressLine1(), b.getAddressLine1()));
        same.put("addressLine2", Objects.equals(a.getAddressLine2(), b.getAddressLine2()));
        same.put("locality", Objects.equals(a.getLocality(), b.getLocality()));
        same.put("city", Objects.equals(a.getCity(), b.getCity()));
        same.put("stateCode", Objects.equals(a.getStateCode(), b.getStateCode()));
        same.put("pinCode", Objects.equals(a.getPinCode(), b.getPinCode()));
        same.put("email", Objects.equals(a.getEmail(), b.getEmail()));
        same.put("phone", Objects.equals(a.getPhone(), b.getPhone()));
        same.put("pan", Objects.equals(a.getPan(), b.getPan()));
        same.put("gstin", Objects.equals(a.getGstin(), b.getGstin()));
        same.put("areaBasis", a.getAreaBasis() == b.getAreaBasis());
        return same.entrySet().stream().filter(e -> !e.getValue()).map(Map.Entry::getKey).toList();
    }
}
