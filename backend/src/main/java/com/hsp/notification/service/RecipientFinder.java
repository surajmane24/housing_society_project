package com.hsp.notification.service;

import com.hsp.flat.entity.LinkRelation;
import com.hsp.notification.api.NotificationAudience;
import com.hsp.notification.api.NotificationAudience.AudienceRequest;
import com.hsp.notification.api.NotificationTypeDefinition;
import com.hsp.notification.api.Recipient;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.RecipientRuleResolver;
import com.hsp.notification.api.RecipientRuleResolver.Candidate;
import com.hsp.notification.api.SocietySwitch;
import com.hsp.notification.api.Source;
import com.hsp.notification.api.Value;
import com.hsp.people.service.NotificationContacts;
import com.hsp.people.service.NotificationContacts.ContactFacts;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Design 5.2 steps 4.1 to 4.3: the Recipients of a request at processing time (BR-4). The resolver of the rule kind gives the
 * candidates; only Active members stay (not Deactivated, not Invited), each once (AC-1.5, E-2); the society switches apply; the
 * type's audience (if any) refines and gives each Recipient his own Values. Runs in the society's transaction.
 */
@Component
public class RecipientFinder {

    private final Map<Class<?>, RecipientRuleResolver<?>> resolvers = new HashMap<>();
    private final Map<String, NotificationAudience> audiences = new HashMap<>();
    private final NotificationContacts contacts;
    private final SocietyNotificationSettingsService settings;

    public RecipientFinder(List<RecipientRuleResolver<?>> resolverBeans, ObjectProvider<NotificationAudience> audienceBeans, NotificationContacts contacts,
            SocietyNotificationSettingsService settings) {
        for (RecipientRuleResolver<?> r : resolverBeans) {
            if (resolvers.put(r.ruleType(), r) != null) {
                throw new IllegalStateException("Two resolvers for the Recipient rule " + r.ruleType().getSimpleName());
            }
        }
        for (NotificationAudience a : (Iterable<NotificationAudience>) audienceBeans.orderedStream()::iterator) {
            for (String type : a.types()) {
                if (audiences.put(type, a) != null) {
                    throw new IllegalStateException("Two audiences for the notification type " + type);
                }
            }
        }
        this.contacts = contacts;
        this.settings = settings;
    }

    /** The Recipients, in the order the rule found them; each Recipient's own Values come from the audience, if any. */
    public List<Recipient> find(NotificationTypeDefinition type, RecipientRule rule, UUID flatId, Source source, Map<String, Value> values) {
        List<Candidate> candidates = candidates(rule);
        candidates = applySwitches(type, candidates);
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<UUID, ContactFacts> facts = contacts.contacts(candidates.stream().map(Candidate::memberId).toList());
        List<Recipient> recipients = new ArrayList<>();
        for (Candidate c : candidates) {
            ContactFacts f = facts.get(c.memberId());
            if (f != null && f.isActive()) {
                // the e-mail code goes to the address that is being confirmed (US-6); every other type only to a confirmed address (BR-9)
                boolean emailUsable = type.unconfirmedEmailAllowed() ? f.email() != null && !f.email().isBlank() : f.emailConfirmed();
                // R-6a: the relations he matched by are kept (stored with the Notification and the Inbox item)
                recipients.add(new Recipient(f.memberId(), f.personId(), f.name(), f.language(), emailUsable, Map.of(), c.relations()));
            }
        }
        NotificationAudience audience = audiences.get(type.code());
        if (audience == null || recipients.isEmpty()) {
            return recipients;
        }
        return List.copyOf(audience.refine(new AudienceRequest(type.code(), flatId, source, values), recipients));
    }

    /** The candidates of the rule, each member once with all relations he matched by. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    List<Candidate> candidates(RecipientRule rule) {
        RecipientRuleResolver resolver = resolvers.get(rule.getClass());
        if (resolver == null) {
            throw new IllegalStateException("No resolver for the Recipient rule " + rule.kind());
        }
        Map<UUID, Set<LinkRelation>> merged = new LinkedHashMap<>();
        for (Candidate c : (List<Candidate>) resolver.candidates(rule)) {
            merged.computeIfAbsent(c.memberId(), k -> EnumSet.noneOf(LinkRelation.class)).addAll(c.relations());
        }
        return merged.entrySet().stream().map(e -> new Candidate(e.getKey(), e.getValue())).toList();
    }

    /** Design 5.2 step 2: bill and payment notifications Off → nobody; tenants Off → Tenant-only candidates removed (Owner link wins). */
    List<Candidate> applySwitches(NotificationTypeDefinition type, List<Candidate> candidates) {
        if (type.switches().isEmpty() || candidates.isEmpty()) {
            return candidates;
        }
        SocietyNotificationSettingsService.Switches s = settings.switches();
        if (type.switches().contains(SocietySwitch.RESIDENT_BILL_PAYMENT) && !s.residentBillPayment()) {
            return List.of();
        }
        if (type.switches().contains(SocietySwitch.TENANTS) && !s.tenantsIncluded()) {
            return candidates.stream()
                    .filter(c -> !(c.relations().contains(LinkRelation.TENANT) && !c.relations().contains(LinkRelation.OWNER)))
                    .toList();
        }
        return candidates;
    }
}
