package com.hsp.badexamples;

import com.hsp.common.tenancy.SocietyContext;
import java.util.function.Function;
import java.util.function.Supplier;

/** Case 11: a method reference to SocietyContext.runAsPlatform. */
public class BadRunAsPlatformReference {
    Function<Supplier<String>, String> reference() {
        return SocietyContext::runAsPlatform;
    }
}
