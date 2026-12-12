package com.hsp.flat.dto;

import com.hsp.flat.entity.FlatType;
import com.hsp.flat.entity.Household;
import com.hsp.flat.entity.LinkRelation;
import com.hsp.society.entity.AreaBasis;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * A flat of the caller as he sees it (design 3.5, AC-9.1 to 9.3): the flat, his own link, and <b>his own household</b> only. The other
 * household gives only the name and the masked number of its primary person. {@code head} means his link is Owner or Tenant: only
 * he sees full numbers (of his own household) and may add or end family members.
 */
public record MyFlat(@Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID flatId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String label,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String wingName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int floor,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) FlatType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) BigDecimal area,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) AreaBasis areaBasis,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID myLinkId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) LinkRelation myRelation,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Household myHousehold,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean primary,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean head,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<LinkView> household,
        String primaryOwnerName, String primaryOwnerMaskedMobile, String primaryTenantName, String primaryTenantMaskedMobile) {}
