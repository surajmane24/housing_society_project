package com.hsp.expense.badexamples;

import com.hsp.billing.service.ChargeService;

/** F-007 (D-1): the expense module reaches into billing. Shared things live in com.hsp.common. */
public class BadBillingUser {

    public String name(ChargeService charges) {
        return charges.toString();
    }
}
