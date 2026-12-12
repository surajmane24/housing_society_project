package com.hsp.flat.dto;

import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.FlatUse;
import com.hsp.society.entity.AreaBasis;
import java.math.BigDecimal;
import java.util.UUID;

/**
 * One flat with its data (F-003 design 3.3). The households and the history flag come with the links (T-19 to T-23); until then
 * {@code hasHistory} is false and the owner household is empty.
 */
public record FlatDetails(UUID id, String label, WingRef wing, String number, int floor, FlatType type, FlatUse use, BigDecimal area,
        AreaBasis areaBasis, String shareCertificateNo, boolean ownerLivesHere, Occupancy occupancy, boolean hasHistory, long version) {}
