package com.hsp.notification.service;

import com.hsp.notification.api.RecipientRule;
import com.hsp.notification.api.RecipientRuleResolver;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** Recipient rule {@code Persons}: the named members (the finder drops those not Active or of another society). */
@Component
class PersonsResolver implements RecipientRuleResolver<RecipientRule.Persons> {

    @Override
    public Class<RecipientRule.Persons> ruleType() {
        return RecipientRule.Persons.class;
    }

    @Override
    public List<Candidate> candidates(RecipientRule.Persons rule) {
        return rule.memberIds().stream().distinct().map(id -> new Candidate(id, Set.of())).toList();
    }
}
