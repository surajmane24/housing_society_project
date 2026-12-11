package com.hsp.badexamples;

import com.hsp.common.tenancy.SocietyContext;
import java.util.UUID;

/** Case 8: SocietyContext.runAs for another society. */
public class BadRunAs {
    void run() {
        SocietyContext.runAs(UUID.randomUUID(), (Runnable) () -> {});
    }
}
