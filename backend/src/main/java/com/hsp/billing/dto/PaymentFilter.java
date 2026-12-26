package com.hsp.billing.dto;

import com.hsp.billing.entity.PaymentMode;
import com.hsp.billing.entity.PaymentStatus;
import java.time.LocalDate;
import java.util.UUID;

/** What the committee looks for in the payments list; every value may be absent (null). Both days are included. */
public record PaymentFilter(LocalDate receivedFrom, LocalDate receivedTo, UUID wingId, UUID flatId, PaymentMode mode, PaymentStatus status, String search) {

    /** The live payments received on these days. */
    public static PaymentFilter live(LocalDate from, LocalDate to) {
        return new PaymentFilter(from, to, null, null, null, PaymentStatus.RECORDED, null);
    }

    /** What somebody typed into the search box may be a name. */
    @Override
    public String toString() {
        return "PaymentFilter";
    }
}
