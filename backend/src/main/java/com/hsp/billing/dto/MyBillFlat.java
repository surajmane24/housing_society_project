package com.hsp.billing.dto;

import com.hsp.flat.entity.LinkRelation;
import java.util.UUID;

/** A flat whose bills the caller may see, and how he is linked to it (OWNER or TENANT). */
public record MyBillFlat(UUID flatId, String label, LinkRelation relation) {}
