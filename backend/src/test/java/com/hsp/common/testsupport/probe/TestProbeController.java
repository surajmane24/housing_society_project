package com.hsp.common.testsupport.probe;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Test classpath only (AC-5.6): probe endpoints used by integration tests. Never packaged in the jar. */
@RestController
@RequestMapping("/api/v1/_test")
public class TestProbeController {

    private static final Logger log = LoggerFactory.getLogger(TestProbeController.class);

    @GetMapping("/log")
    public String logTwoLines() {
        log.info("probe line one");
        log.warn("probe line two");
        return "ok";
    }
}
