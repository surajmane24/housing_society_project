package com.hsp.people.service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * What the people module needs to know about flats, without depending on the flat module (ADR-009 point 6): the flat module
 * implements this port ({@code FlatResidenceLookup}). Used by the people list, the person details and {@code /me}.
 */
public interface ResidenceLookup {

    /** The labels of the current flats of each person (e.g. {@code A-302, B-101}, ordered by label). People without a link are absent. */
    Map<UUID, List<String>> currentFlatLabels(Collection<UUID> memberIds);

    /** Every flat of one person, current first, then the past ones newest first (AC-8.4). */
    List<com.hsp.people.dto.Residence> residencesOf(UUID memberId);
}
