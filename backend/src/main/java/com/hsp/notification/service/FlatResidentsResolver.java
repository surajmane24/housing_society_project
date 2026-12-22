package com.hsp.notification.service;

import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.RecipientRuleResolver;
import com.hsp.flat.service.FlatRecipients.FlatLinkFact;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Recipient rule {@code FlatResidents}: current links of the flat with the asked relations (ended links never match, AC-1.5). */
@Component
class FlatResidentsResolver implements RecipientRuleResolver<RecipientRule.FlatResidents> {

    private final FlatRecipients flats;

    FlatResidentsResolver(FlatRecipients flats) {
        this.flats = flats;
    }

    @Override
    public Class<RecipientRule.FlatResidents> ruleType() {
        return RecipientRule.FlatResidents.class;
    }

    @Override
    public List<Candidate> candidates(RecipientRule.FlatResidents rule) {
        return of(rule, flats.currentLinks(List.of(rule.flatId()), rule.relations()));
    }

    /** BUG-6: the current links of all the rules' flats with one query; each rule keeps the links of its flat and its relations. */
    @Override
    public List<List<Candidate>> candidatesOfAll(List<RecipientRule.FlatResidents> rules) {
        if (rules.size() < 2) {
            return RecipientRuleResolver.super.candidatesOfAll(rules);
        }
        Set<UUID> flatIds = new LinkedHashSet<>();
        Set<LinkRelation> relations = EnumSet.noneOf(LinkRelation.class);
        rules.forEach(r -> {
            flatIds.add(r.flatId());
            relations.addAll(r.relations());
        });
        Map<UUID, List<FlatLinkFact>> byFlat = new HashMap<>();
        flats.currentLinks(flatIds, relations).forEach(l -> byFlat.computeIfAbsent(l.flatId(), k -> new ArrayList<>()).add(l));
        return rules.stream().map(r -> of(r, byFlat.getOrDefault(r.flatId(), List.of()).stream().filter(l -> r.relations().contains(l.relation())).toList()))
                .toList();
    }

    private static List<Candidate> of(RecipientRule.FlatResidents rule, List<FlatLinkFact> links) {
        Map<UUID, Set<LinkRelation>> byMember = new LinkedHashMap<>();
        links.forEach(l -> byMember.computeIfAbsent(l.memberId(), k -> EnumSet.noneOf(LinkRelation.class)).add(l.relation()));
        return byMember.entrySet().stream().map(e -> new Candidate(e.getKey(), e.getValue())).toList();
    }
}
