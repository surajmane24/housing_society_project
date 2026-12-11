package com.hsp.badexamples;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;

/** Case 16: @PreAuthorize("permitAll()") on a handler. */
public class BadPermitAll {
    @GetMapping("/bad-permit-all")
    @PreAuthorize("permitAll()")
    public String open() {
        return "anyone";
    }
}
