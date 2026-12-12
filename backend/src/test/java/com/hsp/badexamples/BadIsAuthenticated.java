package com.hsp.badexamples;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;

/** Case 17: @PreAuthorize("isAuthenticated()"), which every logged-in person passes. */
public class BadIsAuthenticated {
    @GetMapping("/bad-authenticated")
    @PreAuthorize("isAuthenticated()")
    public String open() {
        return "everyone who is logged in";
    }
}
