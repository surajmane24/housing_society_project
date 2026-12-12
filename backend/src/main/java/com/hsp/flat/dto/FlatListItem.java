package com.hsp.flat.dto;

import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.FlatUse;
import java.math.BigDecimal;
import java.util.UUID;

/** One row of the flat list (F-003 design 3.3). Owner and tenant names come with the households (T-23). */
public record FlatListItem(UUID id, String label, UUID wingId, int floor, FlatType type, FlatUse use, BigDecimal area, Occupancy occupancy,
        String primaryOwnerName, String tenantName, boolean agreementExpired, long version) {}
