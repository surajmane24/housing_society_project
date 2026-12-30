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
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Design 5.2 steps 4.1 to 4.3: the Recipients of a request at processing time (BR-4). The resolver of the rule kind gives the
 * candidates; only Active members stay (not Deactivated, not Invited, except for a type with {@code anyStatus}), each once (AC-1.5, E-2); the society switches apply; the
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

    /** What one request asks for (BUG-6: the worker finds the Recipients of a whole batch at once). */
    public record Query(NotificationTypeDefinition type, RecipientRule rule, UUID flatId, Source source, Map<String, Value> values) {}

    /** The Recipients, in the order the rule found them; each Recipient's own Values come from the audience, if any. */
    public List<Recipient> find(NotificationTypeDefinition type, RecipientRule rule, UUID flatId, Source source, Map<String, Value> values) {
        return findAll(List.of(new Query(type, rule, flatId, source, values))).getFirst();
    }

    /**
     * {@link #find} for several requests, in the same order, with the same answer each (BUG-6, AC-1.6): the candidates of rules of one
     * kind come from one call of their resolver, the society switches are read once and the contact facts of all candidates come from
     * one query; the requests of one audience go to {@link NotificationAudience#refineAll} together (BUG-7), which decides each request
     * on its own.
     */
    public List<List<Recipient>> findAll(List<Query> queries) {
        List<List<Candidate>> candidates = candidatesOfAll(queries.stream().map(Query::rule).toList());
        SocietyNotificationSettingsService.Switches[] switches = new SocietyNotificationSettingsService.Switches[1];
        Supplier<SocietyNotificationSettingsService.Switches> once = () -> switches[0] != null ? switches[0] : (switches[0] = settings.switches());
        Set<UUID> members = new LinkedHashSet<>();
        for (int i = 0; i < queries.size(); i++) {
            candidates.set(i, applySwitches(queries.get(i).type(), candidates.get(i), once));
            candidates.get(i).forEach(c -> members.add(c.memberId()));
        }
        Map<UUID, ContactFacts> facts = members.isEmpty() ? Map.of() : contacts.contacts(members);
        List<List<Recipient>> out = new ArrayList<>(queries.size());
        // BUG-7 (AC-1.6): the requests of one audience go to it together (it reads its facts for all of them at once and still decides
        // each request on its own); a request without candidates or without an audience keeps its Recipients as found
        Map<NotificationAudience, List<Integer>> byAudience = new LinkedHashMap<>();
        for (int i = 0; i < queries.size(); i++) {
            Query q = queries.get(i);
            List<Recipient> found = candidates.get(i).isEmpty() ? List.of() : recipients(q.type(), candidates.get(i), facts);
            out.add(found);
            NotificationAudience audience = audiences.get(q.type().code());
            if (audience != null && !found.isEmpty()) {
                byAudience.computeIfAbsent(audience, k -> new ArrayList<>()).add(i);
            }
        }
        byAudience.forEach((audience, positions) -> {
            List<AudienceRequest> requests = new ArrayList<>(positions.size());
            List<List<Recipient>> found = new ArrayList<>(positions.size());
            for (int i : positions) {
                Query q = queries.get(i);
                requests.add(new AudienceRequest(q.type().code(), q.flatId(), q.source(), q.values()));
                found.add(out.get(i));
            }
            List<List<Recipient>> refined = audience.refineAll(requests, found);
            if (refined.size() != positions.size()) {
                throw new IllegalStateException("The audience of " + requests.getFirst().type() + " answered " + refined.size() + " of " + positions.size() + " requests");
            }
            for (int j = 0; j < positions.size(); j++) {
                out.set(positions.get(j), List.copyOf(refined.get(j)));
            }
        });
        return out;
    }

    /** The Active candidates as Recipients, before the type's audience (if any) refines them. */
    private List<Recipient> recipients(NotificationTypeDefinition type, List<Candidate> candidates, Map<UUID, ContactFacts> facts) {
        List<Recipient> recipients = new ArrayList<>();
        for (Candidate c : candidates) {
            ContactFacts f = facts.get(c.memberId());
            // F-025: only the e-mails about the own login address also reach a person who is Invited or Deactivated
            if (f != null && (f.isActive() || type.anyStatus())) {
                // the e-mail code goes to the address that is being confirmed (US-6); every other type only to a confirmed address (BR-9)
                boolean emailUsable = type.addressFromRequest()
                        || (type.unconfirmedEmailAllowed() ? f.email() != null && !f.email().isBlank() : f.emailConfirmed());
                // R-6a: the relations he matched by are kept (stored with the Notification and the Inbox item)
                recipients.add(new Recipient(f.memberId(), f.personId(), f.name(), f.language(), emailUsable, Map.of(), c.relations()));
            }
        }
        return recipients;
    }

    /** The candidates of the rule, each member once with all relations he matched by. */
    List<Candidate> candidates(RecipientRule rule) {
        return candidatesOfAll(List.of(rule)).getFirst();
    }

    /** {@link #candidates} of several rules, in the same order; rules of one kind go to their resolver together. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    List<List<Candidate>> candidatesOfAll(List<RecipientRule> rules) {
        Map<Class<?>, List<Integer>> byKind = new LinkedHashMap<>();
        for (int i = 0; i < rules.size(); i++) {
            byKind.computeIfAbsent(rules.get(i).getClass(), k -> new ArrayList<>()).add(i);
        }
        List<List<Candidate>> out = new ArrayList<>(java.util.Collections.nCopies(rules.size(), List.<Candidate>of()));
        byKind.forEach((kind, positions) -> {
            RecipientRuleResolver resolver = resolvers.get(kind);
            if (resolver == null) {
                throw new IllegalStateException("No resolver for the Recipient rule " + rules.get(positions.getFirst()).kind());
            }
            List<List<Candidate>> found = resolver.candidatesOfAll(positions.stream().map(rules::get).toList());
            for (int j = 0; j < positions.size(); j++) {
                Map<UUID, Set<LinkRelation>> merged = new LinkedHashMap<>();
                for (Candidate c : found.get(j)) {
                    merged.computeIfAbsent(c.memberId(), k -> EnumSet.noneOf(LinkRelation.class)).addAll(c.relations());
                }
                out.set(positions.get(j), merged.entrySet().stream().map(e -> new Candidate(e.getKey(), e.getValue())).toList());
            }
        });
        return out;
    }

    /** Design 5.2 step 2: bill and payment notifications Off → nobody; tenants Off → Tenant-only candidates removed (Owner link wins). */
    List<Candidate> applySwitches(NotificationTypeDefinition type, List<Candidate> candidates) {
        return applySwitches(type, candidates, settings::switches);
    }

    private List<Candidate> applySwitches(NotificationTypeDefinition type, List<Candidate> candidates,
            Supplier<SocietyNotificationSettingsService.Switches> settingsNow) {
        if (type.switches().isEmpty() || candidates.isEmpty()) {
            return candidates;
        }
        SocietyNotificationSettingsService.Switches s = settingsNow.get();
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
