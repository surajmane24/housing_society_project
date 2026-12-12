package com.hsp.goodexamples;

import com.hsp.society.service.SocietyService;
import java.util.UUID;

/**
 * G-F3-1: how every other feature reads the society: through {@code SocietyService}, never through the repository. Must pass
 * every rule ({@code GuardRailGoodExamplesTest}). Never created.
 */
public class GoodSocietyRead {

    private SocietyService societies;

    public String name(UUID societyId) {
        return societies.nameOf(societyId);
    }
}
