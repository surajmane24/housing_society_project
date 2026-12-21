package com.hsp.notification.service;

import com.hsp.flat.entity.LinkRelation;
import com.hsp.flat.service.FlatRecipients;
import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.RecipientRuleResolver;
import java.util.EnumSet;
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
        Map<UUID, Set<LinkRelation>> byMember = new LinkedHashMap<>();
        flats.currentLinks(List.of(rule.flatId()), rule.relations())
                .forEach(l -> byMember.computeIfAbsent(l.memberId(), k -> EnumSet.noneOf(LinkRelation.class)).add(l.relation()));
        return byMember.entrySet().stream().map(e -> new Candidate(e.getKey(), e.getValue())).toList();
    }
}
