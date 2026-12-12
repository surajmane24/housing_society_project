package com.hsp.society.dto;

import com.hsp.society.entity.AreaBasis;
import java.time.LocalDate;
import java.util.UUID;

/**
 * The official data of the society (F-003 design 3.1). {@code pan} and {@code gstin} are null for a caller without
 * {@code SOCIETY_VIEW_TAX} (AC-2.3). {@code profileComplete}: address line 1, city, state and PIN code are set.
 */
public record SocietyProfile(UUID id, String name, String registrationNo, LocalDate registrationDate, String addressLine1,
        String addressLine2, String locality, String city, String stateCode, String pinCode, String email, String phone, String pan,
        String gstin, AreaBasis areaBasis, boolean profileComplete, long version) {}
