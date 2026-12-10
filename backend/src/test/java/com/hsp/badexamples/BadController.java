package com.hsp.badexamples;

import org.springframework.web.bind.annotation.GetMapping;

/** No @PreAuthorize and no @PublicEndpoint (not a bean: no class-level stereotype). */
public class BadController {
    @GetMapping("/bad")
    public String open() {
        return "anyone";
    }
}
