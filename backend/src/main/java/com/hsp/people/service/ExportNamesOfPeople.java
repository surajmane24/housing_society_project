package com.hsp.people.service;

import com.hsp.common.export.ExportNames;
import com.hsp.people.service.ResidentAccessService.MemberSummary;
import com.hsp.society.service.SocietyService;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;

/** The names on an exported file (F-012 AC-8.1): of the society and of the person who made it. No mobile number is read. */
@Service
public class ExportNamesOfPeople implements ExportNames {

    private final SocietyService societies;
    private final ResidentAccessService people;

    public ExportNamesOfPeople(SocietyService societies, ResidentAccessService people) {
        this.societies = societies;
        this.people = people;
    }

    @Override
    public String society(UUID societyId) {
        return societies.letterhead(societyId).name();
    }

    @Override
    public String person(UUID memberId) {
        MemberSummary p = people.summaries(List.of(memberId), false).get(memberId);
        return p == null ? "" : p.name();
    }
}
