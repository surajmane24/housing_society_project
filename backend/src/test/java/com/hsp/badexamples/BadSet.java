package com.hsp.badexamples;

import com.hsp.common.tenancy.SocietyContext;
import java.util.UUID;

/** Case 9: SocietyContext.set for another society. */
public class BadSet {
    void run() {
        SocietyContext.set(UUID.randomUUID());
    }
}
