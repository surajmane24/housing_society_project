package com.hsp.badexamples;

import com.hsp.common.tenancy.SocietyContext;
import java.util.UUID;

/** Case 10: the platform id written by hand; it is caught where it is used, at set. */
public class BadHandWrittenPlatformId {
    void run() {
        SocietyContext.set(new UUID(-1L, -1L));
    }
}
